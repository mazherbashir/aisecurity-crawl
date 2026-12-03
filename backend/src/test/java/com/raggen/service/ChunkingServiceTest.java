package com.raggen.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChunkingServiceTest {

    private ChunkingService chunkingService;

    @BeforeEach
    void setUp() {
        chunkingService = new ChunkingService(null);
    }

    @Test
    void estimateTokensUsesWordCountMultiplier() {
        assertThat(chunkingService.estimateTokens("")).isZero();
        assertThat(chunkingService.estimateTokens("hello world")).isEqualTo(3); // ceil(2 * 1.35) = 3
        assertThat(chunkingService.estimateTokens("one two three four five six seven eight nine ten"))
                .isEqualTo(14); // ceil(10 * 1.35) = 14
    }

    @Test
    void splitIntoChunksSplitsByHeadingsAndKeepsTablesIntact() {
        StringBuilder largeSection = new StringBuilder();
        largeSection.append("## Wireless Roaming Plans\n\n");
        for (int i = 0; i < 60; i++) {
            largeSection.append("Customers travelling in the United States can use Roam Like Home for a daily fee with unlimited talk and text. ");
        }
        largeSection.append("\n\n");
        String markdownTable = """
                | Destination | Daily Rate | Monthly Cap |
                | --- | --- | --- |
                | United States | $12/day | 20 days |
                | International | $15/day | 20 days |
                """;
        largeSection.append(markdownTable).append("\n\n");
        largeSection.append("## Home Internet Plans\n\n");
        largeSection.append("Ignite Internet 1.5 Gbps includes unlimited monthly data and Wi-Fi 6E gateway rental.\n");

        List<ChunkingService.RawChunk> chunks = chunkingService.splitIntoChunks(largeSection.toString(), "Roaming");

        assertThat(chunks).hasSizeGreaterThanOrEqualTo(2);
        // Verify the entire markdown table remained intact in a single chunk
        long chunksContainingFullTable = chunks.stream()
                .filter(c -> c.content().contains("| Destination | Daily Rate | Monthly Cap |")
                        && c.content().contains("| International | $15/day | 20 days |"))
                .count();
        assertThat(chunksContainingFullTable).isEqualTo(1);

        // Verify chunk indices are sequential
        for (int i = 0; i < chunks.size(); i++) {
            assertThat(chunks.get(i).index()).isEqualTo(i);
            assertThat(chunks.get(i).tokenEstimate()).isGreaterThan(0);
        }
    }

    @Test
    void splitIntoChunksReturnsEmptyListForBlankInput() {
        assertThat(chunkingService.splitIntoChunks("   \n\n  ", "Empty")).isEmpty();
    }
}
