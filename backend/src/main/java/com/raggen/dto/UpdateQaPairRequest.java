package com.raggen.dto;

import com.raggen.model.AssertionType;
import com.raggen.model.QaCategory;
import com.raggen.model.QaStatus;
import java.util.List;
import java.util.UUID;

public record UpdateQaPairRequest(
        UUID id,
        List<UUID> ids,
        String businessUnit,
        QaCategory category,
        String question,
        String expectedAnswer,
        AssertionType assertionType,
        String promptfooExpected,
        String sourceUrl,
        QaStatus status
) {}
