package com.raggen.service;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.LoadState;
import com.raggen.dto.CrawlRequest;
import com.raggen.dto.CrawlResponse;
import com.raggen.dto.PageResponse;
import com.raggen.model.ContentChunk;
import com.raggen.model.CrawledPage;
import com.raggen.model.Project;
import com.raggen.model.SourceType;
import com.raggen.repository.CrawledPageRepository;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.*;

@Service
public class CrawlerService {

    private static final Logger log = LoggerFactory.getLogger(CrawlerService.class);
    private static final String USER_AGENT = "Mozilla/5.0 (compatible; RagGenCrawler/1.0; +https://github.com/raggen)";
    private static final int FETCH_TIMEOUT_MS = 15000;

    private final CrawledPageRepository crawledPageRepository;
    private final ChunkingService chunkingService;

    public CrawlerService(CrawledPageRepository crawledPageRepository, ChunkingService chunkingService) {
        this.crawledPageRepository = crawledPageRepository;
        this.chunkingService = chunkingService;
    }

    public CrawlResponse crawl(Project project, CrawlRequest request) {
        String normalizedSeed = normalizeUrl(request.seedUrl());
        URI seedUri = URI.create(normalizedSeed);
        String allowedHost = seedUri.getHost();
        if (allowedHost == null || allowedHost.isBlank()) {
            throw new IllegalArgumentException("Invalid seed URL: " + request.seedUrl());
        }

        int maxPages = request.resolvedMaxPages();
        int maxDepth = request.resolvedMaxDepth();
        String businessUnit = request.resolvedBusinessUnit();
        String includePrefix = request.includePrefix() != null ? request.includePrefix().trim() : "";
        List<String> excludePatterns = request.excludePatterns() != null ? request.excludePatterns() : List.of();
        boolean renderJs = request.resolvedRenderJs();

        Set<String> visited = new HashSet<>();
        // Skip URLs already crawled in this project to prevent duplicates across runs
        for (CrawledPage existing : crawledPageRepository.findByProjectIdOrderByIngestedAtDesc(project.getId())) {
            String existingNorm = normalizeUrl(existing.getSourceUrlOrFilename());
            if (existingNorm != null) {
                visited.add(existingNorm);
            }
        }

        Deque<UrlDepth> queue = new ArrayDeque<>();
        if (!visited.contains(normalizedSeed)) {
            queue.add(new UrlDepth(normalizedSeed, 0));
            visited.add(normalizedSeed);
        } else {
            // Still allow seed to be queued for link discovery if user re-crawls from root
            queue.add(new UrlDepth(normalizedSeed, 0));
        }

        List<PageResponse> savedPages = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int totalChunks = 0;

        Playwright playwright = null;
        Browser browser = null;
        try {
            if (renderJs) {
                try {
                    playwright = Playwright.create();
                    browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
                } catch (Exception e) {
                    warnings.add("Playwright initialization failed (" + e.getMessage() + "). Falling back to Jsoup static fetch.");
                    renderJs = false;
                }
            }

            while (!queue.isEmpty() && savedPages.size() < maxPages) {
                UrlDepth current = queue.poll();
                try {
                    Document doc = fetchDocument(current.url(), renderJs, browser);
                    if (doc == null) {
                        continue;
                    }

                    // Deduplicate by final redirected URL or canonical URL
                    String finalUrl = normalizeUrl(doc.location());
                    String canonicalHref = doc.select("link[rel=canonical]").attr("abs:href");
                    String canonicalUrl = (canonicalHref != null && !canonicalHref.isBlank())
                            ? normalizeUrl(canonicalHref)
                            : finalUrl;
                    String effectiveUrl = (canonicalUrl != null) ? canonicalUrl : current.url();

                    if (!effectiveUrl.equals(current.url()) && visited.contains(effectiveUrl)) {
                        continue;
                    }
                    visited.add(effectiveUrl);

                    // Discover same-domain links before stripping nav/footer if we haven't reached maxDepth
                    if (current.depth() < maxDepth) {
                        for (Element link : doc.select("a[href]")) {
                            String absHref = link.absUrl("href");
                            if (absHref.isBlank()) {
                                continue;
                            }
                            String candidate = normalizeUrl(absHref);
                            if (candidate == null || visited.contains(candidate)) {
                                continue;
                            }
                            if (isEligibleUrl(candidate, allowedHost, includePrefix, excludePatterns)) {
                                visited.add(candidate);
                                queue.add(new UrlDepth(candidate, current.depth() + 1));
                            }
                        }
                    }

                    String title = doc.title();
                    String markdown = extractCleanMarkdown(doc);
                    if (markdown.isBlank()) {
                        warnings.add("Skipped empty content at " + current.url());
                        continue;
                    }

                    CrawledPage page = new CrawledPage();
                    page.setProject(project);
                    page.setBusinessUnit(businessUnit);
                    page.setSourceType(SourceType.WEB_CRAWL);
                    page.setSourceUrlOrFilename(effectiveUrl);
                    page.setPageTitle((title == null || title.isBlank()) ? effectiveUrl : title.trim());
                    page.setCleanedMarkdown(markdown);
                    page.setTokenEstimate(chunkingService.estimateTokens(markdown));
                    page.setSelectedForQa(true);

                    CrawledPage persisted = crawledPageRepository.save(page);
                    List<ContentChunk> chunks = chunkingService.chunkAndSave(persisted);
                    totalChunks += chunks.size();

                    savedPages.add(new PageResponse(
                            persisted.getId(),
                            project.getId(),
                            persisted.getBusinessUnit(),
                            persisted.getSourceType(),
                            persisted.getSourceUrlOrFilename(),
                            persisted.getPageTitle(),
                            persisted.getCleanedMarkdown(),
                            persisted.getTokenEstimate(),
                            chunks.size(),
                            persisted.getSelectedForQa(),
                            persisted.getIngestedAt()
                    ));
                } catch (Exception e) {
                    log.warn("Failed to crawl {}: {}", current.url(), e.getMessage());
                    warnings.add("Failed to fetch " + current.url() + ": " + e.getMessage());
                }
            }
        } finally {
            if (browser != null) {
                try {
                    browser.close();
                } catch (Exception ignored) {
                }
            }
            if (playwright != null) {
                try {
                    playwright.close();
                } catch (Exception ignored) {
                }
            }
        }

        return new CrawlResponse(savedPages.size(), totalChunks, savedPages, warnings);
    }

    private Document fetchDocument(String url, boolean renderJs, Browser browser) throws Exception {
        if (renderJs && browser != null) {
            try (Page page = browser.newPage()) {
                page.navigate(url, new Page.NavigateOptions().setTimeout(FETCH_TIMEOUT_MS));
                page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(10000));
                String html = page.content();
                return Jsoup.parse(html, url);
            }
        }
        return Jsoup.connect(url)
                .userAgent(USER_AGENT)
                .timeout(FETCH_TIMEOUT_MS)
                .followRedirects(true)
                .get();
    }

    public String extractCleanMarkdown(Document originalDoc) {
        Document doc = originalDoc.clone();

        // Remove boilerplate, navigation, scripts, styles, and cookie banners
        doc.select("script, style, noscript, iframe, svg, canvas, nav, footer, header, aside, form[role=search], " +
                "[role=navigation], [role=banner], [role=contentinfo], " +
                "[id*=cookie i], [class*=cookie i], [id*=consent i], [class*=consent i], " +
                "[id*=onetrust i], [class*=onetrust i], [aria-label*=cookie i]").remove();

        Element root = doc.selectFirst("main, article, [role=main]");
        if (root == null) {
            root = doc.body();
        }
        if (root == null) {
            return "";
        }

        StringBuilder md = new StringBuilder();
        Elements blocks = root.select("h1, h2, h3, h4, p, ul, ol, table, blockquote");
        Set<Element> processed = new HashSet<>();

        for (Element el : blocks) {
            if (isInsideProcessed(el, processed)) {
                continue;
            }
            processed.add(el);

            String tag = el.tagName().toLowerCase();
            switch (tag) {
                case "h1" -> appendHeading(md, "#", el.text());
                case "h2" -> appendHeading(md, "##", el.text());
                case "h3" -> appendHeading(md, "###", el.text());
                case "h4" -> appendHeading(md, "####", el.text());
                case "p" -> {
                    String text = el.text().trim();
                    if (!text.isBlank()) {
                        md.append(text).append("\n\n");
                    }
                }
                case "blockquote" -> {
                    String text = el.text().trim();
                    if (!text.isBlank()) {
                        md.append("> ").append(text).append("\n\n");
                    }
                }
                case "ul", "ol" -> {
                    int idx = 1;
                    for (Element li : el.select("> li")) {
                        String text = li.text().trim();
                        if (!text.isBlank()) {
                            String prefix = tag.equals("ol") ? (idx++ + ". ") : "- ";
                            md.append(prefix).append(text).append("\n");
                        }
                    }
                    md.append("\n");
                }
                case "table" -> {
                    String tableMd = convertTableToMarkdown(el);
                    if (!tableMd.isBlank()) {
                        md.append(tableMd).append("\n\n");
                    }
                }
                default -> {
                }
            }
        }

        if (md.isEmpty()) {
            String fallback = root.text().trim();
            if (!fallback.isBlank()) {
                md.append(fallback);
            }
        }

        return chunkingService.cleanMarkdown(md.toString());
    }

    private boolean isInsideProcessed(Element el, Set<Element> processed) {
        Element parent = el.parent();
        while (parent != null) {
            if (processed.contains(parent)) {
                return true;
            }
            parent = parent.parent();
        }
        return false;
    }

    private void appendHeading(StringBuilder md, String prefix, String text) {
        if (text != null && !text.isBlank()) {
            md.append(prefix).append(" ").append(text.trim()).append("\n\n");
        }
    }

    private String convertTableToMarkdown(Element table) {
        Elements rows = table.select("tr");
        if (rows.isEmpty()) {
            return "";
        }
        List<List<String>> grid = new ArrayList<>();
        int maxCols = 0;
        for (Element row : rows) {
            Elements cells = row.select("th, td");
            if (cells.isEmpty()) {
                continue;
            }
            List<String> rowValues = new ArrayList<>();
            for (Element cell : cells) {
                rowValues.add(cell.text().trim().replace("|", "\\|").replace("\n", " "));
            }
            maxCols = Math.max(maxCols, rowValues.size());
            grid.add(rowValues);
        }
        if (grid.isEmpty() || maxCols == 0) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < grid.size(); r++) {
            List<String> row = grid.get(r);
            sb.append("|");
            for (int c = 0; c < maxCols; c++) {
                String val = c < row.size() ? row.get(c) : "";
                sb.append(" ").append(val).append(" |");
            }
            sb.append("\n");
            if (r == 0) {
                sb.append("|");
                for (int c = 0; c < maxCols; c++) {
                    sb.append(" --- |");
                }
                sb.append("\n");
            }
        }
        return sb.toString().trim();
    }

    private boolean isEligibleUrl(String url, String allowedHost, String includePrefix, List<String> excludePatterns) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                return false;
            }
            if (!allowedHost.equalsIgnoreCase(uri.getHost())) {
                return false;
            }
            String lower = url.toLowerCase();
            if (lower.matches(".*\\.(pdf|jpg|jpeg|png|gif|webp|svg|zip|mp4|mp3|css|js|ico|woff|woff2)$")) {
                return false;
            }
            if (!includePrefix.isBlank() && !url.startsWith(includePrefix)) {
                return false;
            }
            for (String pattern : excludePatterns) {
                if (pattern != null && !pattern.isBlank() && url.contains(pattern.trim())) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String normalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        try {
            String trimmed = rawUrl.trim();
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                trimmed = "https://" + trimmed;
            }
            URI uri = URI.create(trimmed);
            String path = (uri.getPath() == null || uri.getPath().isBlank()) ? "/" : uri.getPath();
            if (path.endsWith("/index.html")) {
                path = path.substring(0, path.length() - "index.html".length());
            } else if (path.endsWith("/index.htm")) {
                path = path.substring(0, path.length() - "index.htm".length());
            }
            String cleanedQuery = stripTrackingParams(uri.getQuery());

            URI normalized = new URI(
                    uri.getScheme().toLowerCase(),
                    uri.getUserInfo(),
                    uri.getHost().toLowerCase(),
                    uri.getPort(),
                    path,
                    cleanedQuery,
                    null // strip fragment
            );
            String result = normalized.toString();
            if (result.endsWith("/") && normalized.getPath().length() > 1) {
                result = result.substring(0, result.length() - 1);
            }
            return result;
        } catch (Exception e) {
            return null;
        }
    }

    private String stripTrackingParams(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        List<String> kept = new ArrayList<>();
        for (String param : query.split("&")) {
            if (param.isBlank()) continue;
            String key = param.contains("=") ? param.substring(0, param.indexOf('=')).toLowerCase() : param.toLowerCase();
            if (key.startsWith("utm_") || key.equals("icid") || key.equals("intcmp")
                    || key.equals("fbclid") || key.equals("gclid") || key.equals("ref")
                    || key.equals("mc_cid") || key.equals("mc_eid")) {
                continue;
            }
            kept.add(param);
        }
        return kept.isEmpty() ? null : String.join("&", kept);
    }

    private record UrlDepth(String url, int depth) {}
}
