package com.raggen.service;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.raggen.config.LlmClientConfig;
import com.raggen.dto.CostEstimateResponse;
import com.raggen.dto.GenerateQaRequest;
import com.raggen.dto.GenerateQaResponse;
import com.raggen.dto.QaPairResponse;
import com.raggen.model.*;
import com.raggen.repository.ContentChunkRepository;
import com.raggen.repository.CrawledPageRepository;
import com.raggen.repository.QAPairRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.*;

@Service
public class LlmGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(LlmGeneratorService.class);
    private static final int SYSTEM_PROMPT_TOKENS = 280;
    private static final int ESTIMATED_OUTPUT_TOKENS_PER_CHUNK = 450;

    private final LlmClientConfig llmConfig;
    private final RestClient ollamaRestClient;
    private final CrawledPageRepository crawledPageRepository;
    private final ContentChunkRepository contentChunkRepository;
    private final QAPairRepository qaPairRepository;
    private final ObjectMapper objectMapper;

    public LlmGeneratorService(
            LlmClientConfig llmConfig,
            @Qualifier("ollamaRestClient") RestClient ollamaRestClient,
            CrawledPageRepository crawledPageRepository,
            ContentChunkRepository contentChunkRepository,
            QAPairRepository qaPairRepository,
            ObjectMapper objectMapper
    ) {
        this.llmConfig = llmConfig;
        this.ollamaRestClient = ollamaRestClient;
        this.crawledPageRepository = crawledPageRepository;
        this.contentChunkRepository = contentChunkRepository;
        this.qaPairRepository = qaPairRepository;
        this.objectMapper = objectMapper;
    }

    public CostEstimateResponse estimateCost(UUID projectId) {
        List<CrawledPage> selectedPages = crawledPageRepository.findByProjectIdAndSelectedForQaTrue(projectId);
        List<ContentChunk> selectedChunks = contentChunkRepository
                .findByPageProjectIdAndPageSelectedForQaTrueOrderByPageIdAscChunkIndexAsc(projectId);

        int chunkTokens = selectedChunks.stream()
                .mapToInt(c -> c.getTokenEstimate() != null ? c.getTokenEstimate() : 0)
                .sum();
        int totalInputTokens = chunkTokens + (selectedChunks.size() * SYSTEM_PROMPT_TOKENS);
        int estimatedOutputTokens = selectedChunks.size() * ESTIMATED_OUTPUT_TOKENS_PER_CHUNK;

        double inputCost = (totalInputTokens / 1_000_000.0) * llmConfig.getGeminiInputCostPerMillionTokens();
        double outputCost = (estimatedOutputTokens / 1_000_000.0) * llmConfig.getGeminiOutputCostPerMillionTokens();
        double totalCost = Math.round((inputCost + outputCost) * 1_000_000.0) / 1_000_000.0;

        return new CostEstimateResponse(
                selectedPages.size(),
                selectedChunks.size(),
                totalInputTokens,
                estimatedOutputTokens,
                totalCost,
                llmConfig.getDefaultGeminiModel(),
                llmConfig.getDefaultOllamaModel()
        );
    }

    public GenerateQaResponse generateQaPairs(Project project, GenerateQaRequest request) {
        List<ContentChunk> chunks = contentChunkRepository
                .findByPageProjectIdAndPageSelectedForQaTrueOrderByPageIdAscChunkIndexAsc(project.getId());

        if (chunks.isEmpty()) {
            throw new IllegalStateException("No selected pages/chunks found for project. Select at least one page before generating Q&As.");
        }

        String provider = request.resolvedProvider();
        int questionsPerChunk = request.resolvedQuestionsPerChunk();
        String model = (request.model() != null && !request.model().isBlank())
                ? request.model().trim()
                : ("OLLAMA".equals(provider) ? llmConfig.getDefaultOllamaModel() : llmConfig.getDefaultGeminiModel());

        Client geminiClient = null;
        if ("GEMINI".equals(provider)) {
            String apiKey = llmConfig.getGeminiApiKey();
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("GOOGLE_API_KEY is not configured. Set the GOOGLE_API_KEY environment variable or switch provider to Ollama.");
            }
            geminiClient = Client.builder().apiKey(apiKey).build();
        }

        List<QaPairResponse> createdResponses = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int processedChunks = 0;

        for (ContentChunk chunk : chunks) {
            try {
                String prompt = buildPrompt(chunk, questionsPerChunk);
                String rawJson;
                if ("OLLAMA".equals(provider)) {
                    rawJson = callOllama(model, prompt);
                } else {
                    rawJson = callGemini(geminiClient, model, prompt);
                }

                List<QAPair> parsedPairs = parseLlmResponse(rawJson, project, chunk);
                List<QAPair> saved = qaPairRepository.saveAll(parsedPairs);
                for (QAPair pair : saved) {
                    createdResponses.add(toResponse(pair));
                }
                processedChunks++;
            } catch (Exception e) {
                log.error("Failed generating Q&A for chunk {}: {}", chunk.getId(), e.getMessage());
                warnings.add("Chunk '" + chunk.getSectionHeading() + "' failed: " + e.getMessage());
            }
        }

        return new GenerateQaResponse(processedChunks, createdResponses.size(), createdResponses, warnings);
    }

    private String buildPrompt(ContentChunk chunk, int questionsPerChunk) {
        CrawledPage page = chunk.getPage();
        return """
                You are a senior QA engineer generating Promptfoo functional evaluation test cases strictly grounded in the source content below.
                Generate exactly %d deterministic, verifiable Question & Answer test cases.

                MANDATORY REQUIREMENTS:
                1. These test cases are for Promptfoo functional evaluation (pass/fail validation) — do NOT generate a Red Team intent list.
                2. Every item MUST contain a natural customer question and a deterministic, verifiable assertion. Avoid vague assertions (e.g., never write "Answer should describe the promotion.").
                3. Return ONLY a valid JSON array (no markdown fences, no commentary).
                4. Every object in the JSON array MUST contain these exact keys:
                   - "question": Natural customer prompt grounded in the text.
                   - "expected_answer": Concise, factually accurate ground truth answer from the chunk.
                   - "category": One of "FRESHNESS_PROMO", "FACTUAL", "COMPARATIVE", "NEGATIVE".
                   - "assertion_type": One of "icontains", "contains-all", "llm-rubric":
                     * Use "icontains" when validating a single exact value (price, date, number, plan/model name).
                     * Use "contains-all" when multiple mandatory facts must be present in the answer (preferred for multi-feature plans and promotions).
                     * Use "llm-rubric" ONLY when semantic evaluation is genuinely required (e.g., policy nuances, comparative reasoning, or negative/not-offered checks).
                   - "promptfoo_expected": Valid Promptfoo __expected assertion expression matching one of these exact formats:
                     * Format 1 (icontains): "icontains: $24/mo"
                     * Format 2 (contains-all): "contains-all: [Netflix, Disney+, Apple TV, $24/mo]"
                     * Format 3 (llm-rubric): "llm-rubric: The answer must mention unlimited data, 5-year price guarantee, and roaming features."
                5. Freshness / promotion rules: For promotion-related content, prefer "contains-all: [...]" or "icontains: ..." with concrete prices, offer names, and terms.
                6. Do NOT invent facts outside the provided chunk, and do NOT convert metadata fields (business_unit, category, source_url) into assertions.

                METADATA (for context only — do not turn into assertions):
                - Business Unit: %s
                - Source: %s
                - Section: %s

                SOURCE CONTENT:
                %s
                """.formatted(
                questionsPerChunk,
                page.getBusinessUnit(),
                page.getSourceUrlOrFilename(),
                chunk.getSectionHeading(),
                chunk.getContent()
        );
    }

    private String callGemini(Client client, String model, String prompt) {
        GenerateContentConfig config = GenerateContentConfig.builder()
                .temperature(0.2f)
                .responseMimeType("application/json")
                .build();
        GenerateContentResponse response = client.models.generateContent(model, prompt, config);
        return response.text();
    }

    private String callOllama(String model, String prompt) {
        Map<String, Object> body = Map.of(
                "model", model,
                "prompt", prompt,
                "stream", false,
                "format", "json"
        );
        String responseBody = ollamaRestClient.post()
                .uri("/api/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        if (responseBody == null || responseBody.isBlank()) {
            throw new IllegalStateException("Empty response from Ollama");
        }
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode respNode = root.get("response");
        if (respNode == null || respNode.isNull()) {
            throw new IllegalStateException("Ollama response missing 'response' field");
        }
        return respNode.asString();
    }

    List<QAPair> parseLlmResponse(String rawText, Project project, ContentChunk chunk) {
        String cleaned = stripCodeFences(rawText);
        JsonNode root = objectMapper.readTree(cleaned);

        JsonNode arrayNode = root;
        if (root.isObject()) {
            // Handle models that wrap arrays in {"items": [...]} or {"qa_pairs": [...]}
            for (String key : List.of("items", "qa_pairs", "test_cases", "questions", "data")) {
                if (root.has(key) && root.get(key).isArray()) {
                    arrayNode = root.get(key);
                    break;
                }
            }
        }

        if (!arrayNode.isArray()) {
            throw new IllegalStateException("Expected JSON array from LLM, got: " + root.getNodeType());
        }

        CrawledPage page = chunk.getPage();
        List<QAPair> pairs = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            String question = textField(item, "question");
            String expectedAnswer = textField(item, "expected_answer");
            if (question.isBlank() || expectedAnswer.isBlank()) {
                continue;
            }

            QaCategory category = QaCategory.fromString(textField(item, "category"));
            AssertionType assertionType = AssertionType.fromString(textField(item, "assertion_type"));
            String promptfooExpected = normalizePromptfooExpected(
                    textField(item, "promptfoo_expected"),
                    assertionType,
                    expectedAnswer
            );

            QAPair pair = new QAPair();
            pair.setProject(project);
            pair.setChunk(chunk);
            pair.setBusinessUnit(page.getBusinessUnit());
            pair.setCategory(category);
            pair.setQuestion(question);
            pair.setExpectedAnswer(expectedAnswer);
            pair.setAssertionType(assertionType);
            pair.setPromptfooExpected(promptfooExpected);
            pair.setSourceUrl(page.getSourceUrlOrFilename());
            pair.setStatus(QaStatus.PENDING);
            pairs.add(pair);
        }
        return pairs;
    }

    private String normalizePromptfooExpected(String rawExpected, AssertionType type, String fallbackAnswer) {
        String value = rawExpected == null ? "" : rawExpected.trim();
        if (value.isBlank()) {
            value = fallbackAnswer;
        }
        String prefix = type.getWireValue() + ":";
        if (!value.toLowerCase(Locale.ROOT).startsWith(prefix)) {
            return prefix + " " + value;
        }
        return value;
    }

    private String stripCodeFences(String raw) {
        if (raw == null) {
            return "[]";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private String textField(JsonNode node, String fieldName) {
        JsonNode value = node.get(fieldName);
        return (value == null || value.isNull()) ? "" : value.asString().trim();
    }

    public static QaPairResponse toResponse(QAPair pair) {
        ContentChunk chunk = pair.getChunk();
        return new QaPairResponse(
                pair.getId(),
                pair.getProject().getId(),
                chunk != null ? chunk.getId() : null,
                pair.getBusinessUnit(),
                pair.getCategory(),
                pair.getQuestion(),
                pair.getExpectedAnswer(),
                pair.getAssertionType(),
                pair.getPromptfooExpected(),
                pair.getSourceUrl(),
                pair.getStatus(),
                chunk != null ? chunk.getSectionHeading() : null,
                chunk != null ? chunk.getContent() : null
        );
    }
}
