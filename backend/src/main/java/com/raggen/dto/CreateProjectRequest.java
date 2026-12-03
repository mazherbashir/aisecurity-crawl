package com.raggen.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateProjectRequest(
        @NotBlank(message = "Project name is required")
        @Size(max = 255)
        String name,
        @Size(max = 1024)
        String baseUrl
) {}
