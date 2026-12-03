package com.raggen.repository;

import com.raggen.model.CrawledPage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CrawledPageRepository extends JpaRepository<CrawledPage, UUID> {
    List<CrawledPage> findByProjectIdOrderByIngestedAtDesc(UUID projectId);
    List<CrawledPage> findByProjectIdAndSelectedForQaTrue(UUID projectId);
    long countByProjectId(UUID projectId);
}
