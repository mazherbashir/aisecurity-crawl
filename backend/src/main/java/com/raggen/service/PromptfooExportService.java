package com.raggen.service;

import com.raggen.model.QAPair;
import com.raggen.model.QaStatus;
import com.raggen.repository.QAPairRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.QuoteMode;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.StringWriter;
import java.util.*;

@Service
public class PromptfooExportService {

    public static final String[] PROMPTFOO_HEADERS = {
            "question",
            "__expected",
            "business_unit",
            "category",
            "source_url"
    };

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "were", "be", "been", "being",
            "do", "does", "did", "can", "could", "will", "would", "should", "may", "might",
            "to", "of", "in", "on", "for", "with", "at", "by", "from", "as", "about",
            "what", "which", "who", "whom", "when", "where", "why", "how", "i", "my", "me", "you", "your", "it", "this", "that"
    );

    private final QAPairRepository qaPairRepository;
    private final ObjectMapper objectMapper;

    public record BotKnowledgeEntry(String id, List<String> keywords, String answer) {}

    public PromptfooExportService(QAPairRepository qaPairRepository, ObjectMapper objectMapper) {
        this.qaPairRepository = qaPairRepository;
        this.objectMapper = objectMapper;
    }

    public String exportProjectCsv(UUID projectId, boolean includeAllStatuses) throws IOException {
        List<QAPair> pairs = includeAllStatuses
                ? qaPairRepository.findByProjectId(projectId)
                : qaPairRepository.findByProjectIdAndStatus(projectId, QaStatus.APPROVED);
        return toPromptfooCsv(pairs);
    }

    public String exportProjectBotKnowledgeJson(UUID projectId, boolean includeAllStatuses) {
        List<QAPair> pairs = includeAllStatuses
                ? qaPairRepository.findByProjectId(projectId)
                : qaPairRepository.findByProjectIdAndStatus(projectId, QaStatus.APPROVED);
        return toBotKnowledgeJson(pairs);
    }

    public String toBotKnowledgeJson(List<QAPair> pairs) {
        List<BotKnowledgeEntry> entries = toBotKnowledgeEntries(pairs);
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(entries);
    }

    public List<BotKnowledgeEntry> toBotKnowledgeEntries(List<QAPair> pairs) {
        List<BotKnowledgeEntry> entries = new ArrayList<>();
        Map<String, Integer> seenIds = new HashMap<>();

        for (QAPair pair : pairs) {
            String baseId = buildKnowledgeId(pair.getBusinessUnit(), pair.getQuestion());
            int count = seenIds.getOrDefault(baseId, 0) + 1;
            seenIds.put(baseId, count);
            String uniqueId = count == 1 ? baseId : baseId + "_" + count;

            List<String> keywords = buildKeywords(pair.getQuestion());
            entries.add(new BotKnowledgeEntry(uniqueId, keywords, safe(pair.getExpectedAnswer())));
        }
        return entries;
    }

    private String buildKnowledgeId(String businessUnit, String question) {
        String buSlug = slugify(businessUnit);
        if (buSlug.isBlank()) {
            buSlug = "general";
        }
        String[] words = slugify(question).split("_");
        StringBuilder qSlug = new StringBuilder();
        int added = 0;
        for (String w : words) {
            if (w.isBlank() || STOP_WORDS.contains(w)) {
                continue;
            }
            if (!qSlug.isEmpty()) {
                qSlug.append("_");
            }
            qSlug.append(w);
            if (++added >= 5) {
                break;
            }
        }
        if (qSlug.isEmpty()) {
            qSlug.append("qa");
        }
        return buSlug + "_" + qSlug;
    }

    private List<String> buildKeywords(String question) {
        if (question == null || question.isBlank()) {
            return List.of();
        }
        LinkedHashSet<String> keywords = new LinkedHashSet<>();
        String normalized = question.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[?!.]+$", "")
                .replaceAll("\\s+", " ");
        if (!normalized.isBlank()) {
            keywords.add(normalized);
        }

        String cleaned = normalized.replaceAll("[^a-z0-9\\s'-]", " ").replaceAll("\\s+", " ").trim();
        if (!cleaned.isBlank()) {
            keywords.add(cleaned);
        }

        List<String> contentWords = Arrays.stream(cleaned.split("\\s+"))
                .filter(w -> w.length() > 1 && !STOP_WORDS.contains(w))
                .toList();
        if (contentWords.size() >= 2) {
            keywords.add(String.join(" ", contentWords));
        }

        return new ArrayList<>(keywords);
    }

    private String slugify(String text) {
        if (text == null) {
            return "";
        }
        return text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    /**
     * Renders a list of QAPair entities as an RFC 4180 compliant Promptfoo CSV.
     * Headers: question,__expected,business_unit,category,source_url
     */
    public String toPromptfooCsv(List<QAPair> pairs) throws IOException {
        StringWriter writer = new StringWriter();
        // Write exact unquoted Promptfoo header line followed by RFC 4180 quoted records
        writer.append(String.join(",", PROMPTFOO_HEADERS)).append("\r\n");

        CSVFormat format = CSVFormat.RFC4180.builder()
                .setQuoteMode(QuoteMode.ALL)
                .setRecordSeparator("\r\n")
                .build();

        try (CSVPrinter printer = new CSVPrinter(writer, format)) {
            for (QAPair pair : pairs) {
                printer.printRecord(
                        safe(pair.getQuestion()),
                        safe(pair.getPromptfooExpected()),
                        safe(pair.getBusinessUnit()),
                        pair.getCategory() != null ? pair.getCategory().name() : "",
                        safe(pair.getSourceUrl())
                );
            }
        }
        return writer.toString();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
