package com.raggen.repository;

import com.raggen.model.ContentChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ContentChunkRepository extends JpaRepository<ContentChunk, UUID> {
    List<ContentChunk> findByPageIdOrderByChunkIndexAsc(UUID pageId);

    @Query("SELECT c FROM ContentChunk c JOIN FETCH c.page p WHERE p.project.id = :projectId AND p.selectedForQa = true ORDER BY p.id ASC, c.chunkIndex ASC")
    List<ContentChunk> findByPageProjectIdAndPageSelectedForQaTrueOrderByPageIdAscChunkIndexAsc(@Param("projectId") UUID projectId);

    long countByPageId(UUID pageId);
}
