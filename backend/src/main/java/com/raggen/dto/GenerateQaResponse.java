package com.raggen.dto;

import java.util.List;

public record GenerateQaResponse(
        int chunksProcessed,
        int qaPairsCreated,
        List<QaPairResponse> qaPairs,
        List<String> warnings
) {}
