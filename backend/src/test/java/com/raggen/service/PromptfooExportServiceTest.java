package com.raggen.service;

import com.raggen.model.AssertionType;
import com.raggen.model.QAPair;
import com.raggen.model.QaCategory;
import com.raggen.model.QaStatus;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PromptfooExportServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PromptfooExportService exportService = new PromptfooExportService(null, objectMapper);

    @Test
    void exportsExactPromptfooHeadersAndEscapesCommasQuotesAndNewlines() throws IOException {
        QAPair pair1 = new QAPair();
        pair1.setQuestion("What is the daily US roaming rate?");
        pair1.setAssertionType(AssertionType.ICONTAINS);
        pair1.setPromptfooExpected("icontains: $10");
        pair1.setBusinessUnit("Wireless");
        pair1.setCategory(QaCategory.FACTUAL);
        pair1.setSourceUrl("https://www.example.com/roaming");
        pair1.setStatus(QaStatus.APPROVED);

        QAPair pair2 = new QAPair();
        pair2.setQuestion("Does the \"Ignite\" plan include Wi-Fi 6E, and what is the promo?");
        pair2.setAssertionType(AssertionType.LLM_RUBRIC);
        pair2.setPromptfooExpected("llm-rubric: Must state \"Wi-Fi 6E\" is included,\nand price is $72.87/mo");
        pair2.setBusinessUnit("Internet");
        pair2.setCategory(QaCategory.FRESHNESS_PROMO);
        pair2.setSourceUrl("https://www.example.com/internet?promo=1,2");
        pair2.setStatus(QaStatus.APPROVED);

        String csv = exportService.toPromptfooCsv(List.of(pair1, pair2));

        // Verify exact first header line
        assertThat(csv).startsWith("question,__expected,business_unit,category,source_url\r\n");
        // Verify RFC 4180 escaped double quotes
        assertThat(csv).contains("\"\"Ignite\"\"");

        // Parse back with RFC 4180 parser to prove lossless round-trip
        try (CSVParser parser = CSVFormat.RFC4180.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .build()
                .parse(new StringReader(csv))) {
            List<CSVRecord> records = parser.getRecords();
            assertThat(records).hasSize(2);

            assertThat(records.get(0).get("question")).isEqualTo("What is the daily US roaming rate?");
            assertThat(records.get(0).get("__expected")).isEqualTo("icontains: $10");
            assertThat(records.get(0).get("business_unit")).isEqualTo("Wireless");
            assertThat(records.get(0).get("category")).isEqualTo("FACTUAL");
            assertThat(records.get(0).get("source_url")).isEqualTo("https://www.example.com/roaming");

            assertThat(records.get(1).get("question"))
                    .isEqualTo("Does the \"Ignite\" plan include Wi-Fi 6E, and what is the promo?");
            assertThat(records.get(1).get("__expected"))
                    .isEqualTo("llm-rubric: Must state \"Wi-Fi 6E\" is included,\nand price is $72.87/mo");
            assertThat(records.get(1).get("source_url"))
                    .isEqualTo("https://www.example.com/internet?promo=1,2");
        }
    }

    @Test
    void exportsBotKnowledgeJsonWithIdKeywordsAndAnswer() {
        QAPair pair = new QAPair();
        pair.setBusinessUnit("Wireless");
        pair.setQuestion("What is the daily US roaming rate?");
        pair.setExpectedAnswer("The daily US roaming rate is $12/day with Roam Like Home.");
        pair.setStatus(QaStatus.APPROVED);

        String json = exportService.toBotKnowledgeJson(List.of(pair));
        JsonNode root = objectMapper.readTree(json);

        assertThat(root.isArray()).isTrue();
        assertThat(root).hasSize(1);
        JsonNode entry = root.get(0);
        assertThat(entry.get("id").asString()).isEqualTo("wireless_daily_us_roaming_rate");
        assertThat(entry.get("keywords").isArray()).isTrue();
        assertThat(entry.get("keywords").get(0).asString()).isEqualTo("what is the daily us roaming rate");
        assertThat(entry.get("answer").asString())
                .isEqualTo("The daily US roaming rate is $12/day with Roam Like Home.");
    }
}
