package com.raggen.dto;

public record CostEstimateResponse(
        int selectedPages,
        int selectedChunks,
        int totalInputTokens,
        int estimatedOutputTokens,
        double estimatedGeminiCostUsd,
        String defaultGeminiModel,
        String defaultOllamaModel
) {}
