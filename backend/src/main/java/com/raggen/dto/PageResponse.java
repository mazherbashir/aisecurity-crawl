package com.raggen.dto;

import com.raggen.model.SourceType;
import java.time.Instant;
import java.util.UUID;

public record PageResponse(
        UUID id,
        UUID projectId,
        String businessUnit,
        SourceType sourceType,
        String sourceUrlOrFilename,
        String pageTitle,
        String cleanedMarkdown,
        int tokenEstimate,
        int chunkCount,
        boolean selectedForQa,
        Instant ingestedAt
) {}
