package com.raggen.dto;

import com.raggen.model.AssertionType;
import com.raggen.model.QaCategory;
import com.raggen.model.QaStatus;
import java.util.UUID;

public record QaPairResponse(
        UUID id,
        UUID projectId,
        UUID chunkId,
        String businessUnit,
        QaCategory category,
        String question,
        String expectedAnswer,
        AssertionType assertionType,
        String promptfooExpected,
        String sourceUrl,
        QaStatus status,
        String sourceChunkHeading,
        String sourceChunkContent
) {}
