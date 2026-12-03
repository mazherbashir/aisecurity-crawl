package com.raggen.service;

import com.raggen.model.ContentChunk;
import com.raggen.model.CrawledPage;
import com.raggen.repository.ContentChunkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChunkingService {

    public static final int TARGET_MIN_TOKENS = 600;
    public static final int TARGET_MAX_TOKENS = 1000;
    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{2,3})\\s+(.+)$");

    private final ContentChunkRepository contentChunkRepository;

    public ChunkingService(ContentChunkRepository contentChunkRepository) {
        this.contentChunkRepository = contentChunkRepository;
    }

    public record RawChunk(int index, String sectionHeading, String content, int tokenEstimate) {}

    public int estimateTokens(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        String[] words = text.trim().split("\\s+");
        return (int) Math.ceil(words.length * 1.35);
    }

    public String cleanMarkdown(String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = raw.replace("\r\n", "\n").replace("\r", "\n");
        normalized = normalized.replaceAll("[ \\t]+\\n", "\n");
        normalized = normalized.replaceAll("\\n{3,}", "\n\n");
        return normalized.trim();
    }

    /**
     * Splits cleaned Markdown by ## / ### headings targeting ~600-1,000 tokens per chunk,
     * while keeping Markdown tables intact.
     */
    public List<RawChunk> splitIntoChunks(String markdown, String defaultHeading) {
        String cleaned = cleanMarkdown(markdown);
        if (cleaned.isBlank()) {
            return List.of();
        }

        String fallbackHeading = (defaultHeading == null || defaultHeading.isBlank())
                ? "Overview"
                : defaultHeading.trim();

        // Step 1: Split into heading-delimited sections
        List<Section> sections = splitByHeadings(cleaned, fallbackHeading);

        // Step 2: Subdivide any oversized sections (> TARGET_MAX_TOKENS) while keeping tables intact
        List<Section> sizedSections = new ArrayList<>();
        for (Section sec : sections) {
            if (estimateTokens(sec.content) <= TARGET_MAX_TOKENS) {
                sizedSections.add(sec);
            } else {
                sizedSections.addAll(subdivideSectionPreservingTables(sec));
            }
        }

        // Step 3: Merge consecutive tiny sections when combined size stays <= TARGET_MAX_TOKENS
        // and the current accumulator is below TARGET_MIN_TOKENS
        List<RawChunk> result = new ArrayList<>();
        String currentHeading = null;
        StringBuilder currentBody = new StringBuilder();
        int currentTokens = 0;

        for (Section sec : sizedSections) {
            int secTokens = estimateTokens(sec.content);
            if (secTokens == 0) {
                continue;
            }
            if (currentBody.isEmpty()) {
                currentHeading = sec.heading;
                currentBody.append(sec.content);
                currentTokens = secTokens;
            } else if (currentTokens < TARGET_MIN_TOKENS && (currentTokens + secTokens) <= TARGET_MAX_TOKENS) {
                currentBody.append("\n\n").append(sec.content);
                currentTokens = estimateTokens(currentBody.toString());
            } else {
                result.add(new RawChunk(result.size(), currentHeading, currentBody.toString().trim(), currentTokens));
                currentHeading = sec.heading;
                currentBody = new StringBuilder(sec.content);
                currentTokens = secTokens;
            }
        }

        if (!currentBody.isEmpty()) {
            result.add(new RawChunk(result.size(), currentHeading, currentBody.toString().trim(), currentTokens));
        }

        return result;
    }

    private List<Section> splitByHeadings(String cleaned, String fallbackHeading) {
        List<Section> sections = new ArrayList<>();
        String[] lines = cleaned.split("\n");
        String activeHeading = fallbackHeading;
        StringBuilder buffer = new StringBuilder();

        for (String line : lines) {
            Matcher matcher = HEADING_PATTERN.matcher(line.trim());
            if (matcher.matches()) {
                String content = buffer.toString().trim();
                if (!content.isBlank()) {
                    sections.add(new Section(activeHeading, content));
                }
                activeHeading = matcher.group(2).trim();
                buffer = new StringBuilder();
                buffer.append(line).append("\n");
            } else {
                buffer.append(line).append("\n");
            }
        }

        String remaining = buffer.toString().trim();
        if (!remaining.isBlank()) {
            sections.add(new Section(activeHeading, remaining));
        }
        return sections;
    }

    private List<Section> subdivideSectionPreservingTables(Section section) {
        List<String> blocks = extractAtomicBlocks(section.content);
        List<Section> subSections = new ArrayList<>();

        StringBuilder current = new StringBuilder();
        int part = 1;
        for (String block : blocks) {
            int blockTokens = estimateTokens(block);
            int currentTokens = estimateTokens(current.toString());

            if (!current.isEmpty() && (currentTokens + blockTokens) > TARGET_MAX_TOKENS) {
                String heading = part == 1 ? section.heading : section.heading + " (Part " + part + ")";
                subSections.add(new Section(heading, current.toString().trim()));
                part++;
                current = new StringBuilder(block);
            } else {
                if (!current.isEmpty()) {
                    current.append("\n\n");
                }
                current.append(block);
            }
        }

        if (!current.isEmpty()) {
            String heading = part == 1 ? section.heading : section.heading + " (Part " + part + ")";
            subSections.add(new Section(heading, current.toString().trim()));
        }
        return subSections;
    }

    /**
     * Breaks text into paragraphs while treating entire Markdown tables as indivisible blocks.
     */
    private List<String> extractAtomicBlocks(String text) {
        List<String> blocks = new ArrayList<>();
        String[] lines = text.split("\n");
        StringBuilder current = new StringBuilder();
        boolean inTable = false;

        for (String line : lines) {
            boolean isTableLine = line.trim().startsWith("|") && line.trim().endsWith("|");
            if (isTableLine) {
                if (!inTable && !current.isEmpty()) {
                    blocks.add(current.toString().trim());
                    current = new StringBuilder();
                }
                inTable = true;
                if (!current.isEmpty()) {
                    current.append("\n");
                }
                current.append(line);
            } else if (line.isBlank()) {
                if (!current.isEmpty()) {
                    blocks.add(current.toString().trim());
                    current = new StringBuilder();
                }
                inTable = false;
            } else {
                if (inTable && !current.isEmpty()) {
                    blocks.add(current.toString().trim());
                    current = new StringBuilder();
                    inTable = false;
                }
                if (!current.isEmpty()) {
                    current.append("\n");
                }
                current.append(line);
            }
        }

        if (!current.isEmpty()) {
            blocks.add(current.toString().trim());
        }
        return blocks;
    }

    @Transactional
    public List<ContentChunk> chunkAndSave(CrawledPage page) {
        String cleaned = cleanMarkdown(page.getCleanedMarkdown());
        page.setCleanedMarkdown(cleaned);
        page.setTokenEstimate(estimateTokens(cleaned));

        List<RawChunk> rawChunks = splitIntoChunks(cleaned, page.getPageTitle());
        List<ContentChunk> entities = new ArrayList<>();
        for (RawChunk raw : rawChunks) {
            ContentChunk chunk = new ContentChunk(
                    page,
                    raw.index(),
                    raw.sectionHeading(),
                    raw.content(),
                    raw.tokenEstimate()
            );
            entities.add(chunk);
        }
        return contentChunkRepository.saveAll(entities);
    }

    private record Section(String heading, String content) {}
}
