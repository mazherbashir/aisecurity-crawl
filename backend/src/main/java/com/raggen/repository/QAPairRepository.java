package com.raggen.repository;

import com.raggen.model.QAPair;
import com.raggen.model.QaStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface QAPairRepository extends JpaRepository<QAPair, UUID> {
    List<QAPair> findByProjectId(UUID projectId);
    List<QAPair> findByProjectIdAndStatus(UUID projectId, QaStatus status);
    long countByProjectId(UUID projectId);
    long countByProjectIdAndStatus(UUID projectId, QaStatus status);
}
