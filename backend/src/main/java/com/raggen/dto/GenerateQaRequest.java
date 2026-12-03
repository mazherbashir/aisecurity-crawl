package com.raggen.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record GenerateQaRequest(
        String provider,
        String model,
        @Min(1) @Max(10)
        Integer questionsPerChunk
) {
    public String resolvedProvider() {
        return (provider == null || provider.isBlank()) ? "GEMINI" : provider.trim().toUpperCase();
    }

    public int resolvedQuestionsPerChunk() {
        return questionsPerChunk != null ? questionsPerChunk : 3;
    }
}
