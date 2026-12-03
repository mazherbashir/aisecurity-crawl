package com.raggen.dto;

import jakarta.validation.constraints.NotNull;

public record SelectPageRequest(
        @NotNull(message = "selectedForQa is required")
        Boolean selectedForQa
) {}
