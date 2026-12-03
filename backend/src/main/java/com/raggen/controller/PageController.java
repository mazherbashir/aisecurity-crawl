package com.raggen.controller;

import com.raggen.dto.ChunkResponse;
import com.raggen.dto.PageResponse;
import com.raggen.dto.SelectPageRequest;
import com.raggen.model.CrawledPage;
import com.raggen.repository.ContentChunkRepository;
import com.raggen.repository.CrawledPageRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/pages")
public class PageController {

    private final CrawledPageRepository crawledPageRepository;
    private final ContentChunkRepository contentChunkRepository;

    public PageController(
            CrawledPageRepository crawledPageRepository,
            ContentChunkRepository contentChunkRepository
    ) {
        this.crawledPageRepository = crawledPageRepository;
        this.contentChunkRepository = contentChunkRepository;
    }

    @PatchMapping("/{pageId}/select")
    @Transactional
    public PageResponse toggleSelect(@PathVariable UUID pageId, @Valid @RequestBody SelectPageRequest request) {
        CrawledPage page = crawledPageRepository.findById(pageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Page not found: " + pageId));
        page.setSelectedForQa(request.selectedForQa());
        CrawledPage saved = crawledPageRepository.save(page);

        return new PageResponse(
                saved.getId(),
                saved.getProject().getId(),
                saved.getBusinessUnit(),
                saved.getSourceType(),
                saved.getSourceUrlOrFilename(),
                saved.getPageTitle(),
                saved.getCleanedMarkdown(),
                saved.getTokenEstimate(),
                (int) contentChunkRepository.countByPageId(saved.getId()),
                Boolean.TRUE.equals(saved.getSelectedForQa()),
                saved.getIngestedAt()
        );
    }

    @GetMapping("/{pageId}/chunks")
    @Transactional(readOnly = true)
    public List<ChunkResponse> listChunks(@PathVariable UUID pageId) {
        if (!crawledPageRepository.existsById(pageId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Page not found: " + pageId);
        }
        return contentChunkRepository.findByPageIdOrderByChunkIndexAsc(pageId).stream()
                .map(c -> new ChunkResponse(
                        c.getId(),
                        pageId,
                        c.getChunkIndex(),
                        c.getSectionHeading(),
                        c.getContent(),
                        c.getTokenEstimate()
                ))
                .toList();
    }

    @DeleteMapping("/{pageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deletePage(@PathVariable UUID pageId) {
        CrawledPage page = crawledPageRepository.findById(pageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Page not found: " + pageId));
        crawledPageRepository.delete(page);
    }
}
