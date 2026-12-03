package com.raggen.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record CrawlRequest(
        @NotBlank(message = "Seed URL is required")
        String seedUrl,
        String businessUnit,
        @Min(0) @Max(5)
        Integer maxDepth,
        @Min(1) @Max(200)
        Integer maxPages,
        String includePrefix,
        List<String> excludePatterns,
        Boolean renderJs
) {
    public String resolvedBusinessUnit() {
        return (businessUnit == null || businessUnit.isBlank()) ? "General" : businessUnit.trim();
    }

    public int resolvedMaxDepth() {
        return maxDepth != null ? maxDepth : 1;
    }

    public int resolvedMaxPages() {
        return maxPages != null ? maxPages : 5;
    }

    public boolean resolvedRenderJs() {
        return Boolean.TRUE.equals(renderJs);
    }
}
