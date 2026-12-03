package com.raggen.dto;

import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(
        UUID id,
        String name,
        String baseUrl,
        Instant createdAt,
        long pageCount,
        long qaCount,
        long approvedQaCount
) {}
