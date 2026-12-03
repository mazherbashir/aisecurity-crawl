package com.raggen.dto;

import java.util.List;

public record CrawlResponse(
        int pagesCrawled,
        int chunksCreated,
        List<PageResponse> pages,
        List<String> warnings
) {}
