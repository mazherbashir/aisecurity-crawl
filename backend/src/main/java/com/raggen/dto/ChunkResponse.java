package com.raggen.dto;

import java.util.UUID;

public record ChunkResponse(
        UUID id,
        UUID pageId,
        int chunkIndex,
        String sectionHeading,
        String content,
        int tokenEstimate
) {}
