package com.raggen.service;

import com.raggen.dto.PageResponse;
import com.raggen.model.ContentChunk;
import com.raggen.model.CrawledPage;
import com.raggen.model.Project;
import com.raggen.model.SourceType;
import com.raggen.repository.CrawledPageRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class DocumentParserService {

    private final CrawledPageRepository crawledPageRepository;
    private final ChunkingService chunkingService;

    public DocumentParserService(CrawledPageRepository crawledPageRepository, ChunkingService chunkingService) {
        this.crawledPageRepository = crawledPageRepository;
        this.chunkingService = chunkingService;
    }

    @Transactional
    public List<PageResponse> parseAndSave(Project project, List<MultipartFile> files, String businessUnit) throws IOException {
        String resolvedBu = (businessUnit == null || businessUnit.isBlank()) ? "General" : businessUnit.trim();
        List<PageResponse> responses = new ArrayList<>();

        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.txt";
            String markdown = extractMarkdown(file, filename);

            CrawledPage page = new CrawledPage();
            page.setProject(project);
            page.setBusinessUnit(resolvedBu);
            page.setSourceType(SourceType.FILE_UPLOAD);
            page.setSourceUrlOrFilename(filename);
            page.setPageTitle(stripExtension(filename));
            page.setCleanedMarkdown(markdown);
            page.setTokenEstimate(chunkingService.estimateTokens(markdown));
            page.setSelectedForQa(true);

            CrawledPage persisted = crawledPageRepository.save(page);
            List<ContentChunk> chunks = chunkingService.chunkAndSave(persisted);

            responses.add(new PageResponse(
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
        }
        return responses;
    }

    public String extractMarkdown(MultipartFile file, String filename) throws IOException {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return extractPdf(file.getBytes());
        } else if (lower.endsWith(".docx")) {
            try (InputStream is = file.getInputStream()) {
                return extractDocx(is);
            }
        } else if (lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".txt")) {
            String raw = new String(file.getBytes(), StandardCharsets.UTF_8);
            return chunkingService.cleanMarkdown(raw);
        } else {
            throw new IllegalArgumentException("Unsupported file format: " + filename + ". Supported formats: .pdf, .docx, .md, .txt");
        }
    }

    private String extractPdf(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(document);
            return chunkingService.cleanMarkdown(text);
        }
    }

    private String extractDocx(InputStream is) throws IOException {
        StringBuilder md = new StringBuilder();
        try (XWPFDocument document = new XWPFDocument(is)) {
            for (IBodyElement bodyElement : document.getBodyElements()) {
                if (bodyElement instanceof XWPFParagraph paragraph) {
                    String text = paragraph.getText();
                    if (text == null || text.isBlank()) {
                        continue;
                    }
                    String style = paragraph.getStyle();
                    if (style != null) {
                        String lowerStyle = style.toLowerCase(Locale.ROOT);
                        if (lowerStyle.contains("heading1") || lowerStyle.equals("heading 1")) {
                            md.append("# ").append(text.trim()).append("\n\n");
                            continue;
                        } else if (lowerStyle.contains("heading2") || lowerStyle.equals("heading 2")) {
                            md.append("## ").append(text.trim()).append("\n\n");
                            continue;
                        } else if (lowerStyle.contains("heading3") || lowerStyle.equals("heading 3")) {
                            md.append("### ").append(text.trim()).append("\n\n");
                            continue;
                        }
                    }
                    md.append(text.trim()).append("\n\n");
                } else if (bodyElement instanceof XWPFTable table) {
                    List<XWPFTableRow> rows = table.getRows();
                    if (rows.isEmpty()) {
                        continue;
                    }
                    int maxCols = rows.stream().mapToInt(r -> r.getTableCells().size()).max().orElse(0);
                    if (maxCols == 0) {
                        continue;
                    }
                    for (int r = 0; r < rows.size(); r++) {
                        List<XWPFTableCell> cells = rows.get(r).getTableCells();
                        md.append("|");
                        for (int c = 0; c < maxCols; c++) {
                            String val = c < cells.size()
                                    ? cells.get(c).getText().trim().replace("|", "\\|").replace("\n", " ")
                                    : "";
                            md.append(" ").append(val).append(" |");
                        }
                        md.append("\n");
                        if (r == 0) {
                            md.append("|");
                            for (int c = 0; c < maxCols; c++) {
                                md.append(" --- |");
                            }
                            md.append("\n");
                        }
                    }
                    md.append("\n");
                }
            }
        }
        return chunkingService.cleanMarkdown(md.toString());
    }

    private String stripExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        return lastDot > 0 ? filename.substring(0, lastDot) : filename;
    }
}
