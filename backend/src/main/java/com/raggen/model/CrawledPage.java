package com.raggen.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "crawled_pages")
public class CrawledPage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(name = "business_unit", nullable = false, length = 128)
    private String businessUnit = "General";

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private SourceType sourceType;

    @Column(name = "source_url_or_filename", nullable = false, length = 2048)
    private String sourceUrlOrFilename;

    @Column(name = "page_title", length = 512)
    private String pageTitle;

    @Column(name = "cleaned_markdown", columnDefinition = "TEXT")
    private String cleanedMarkdown;

    @Column(name = "token_estimate", nullable = false)
    private Integer tokenEstimate = 0;

    @Column(name = "selected_for_qa", nullable = false)
    private Boolean selectedForQa = true;

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private Instant ingestedAt;

    @OneToMany(mappedBy = "page", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("chunkIndex ASC")
    private List<ContentChunk> chunks = new ArrayList<>();

    public CrawledPage() {
    }

    @PrePersist
    protected void onCreate() {
        if (this.ingestedAt == null) {
            this.ingestedAt = Instant.now();
        }
        if (this.selectedForQa == null) {
            this.selectedForQa = true;
        }
        if (this.tokenEstimate == null) {
            this.tokenEstimate = 0;
        }
        if (this.businessUnit == null || this.businessUnit.isBlank()) {
            this.businessUnit = "General";
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Project getProject() {
        return project;
    }

    public void setProject(Project project) {
        this.project = project;
    }

    public String getBusinessUnit() {
        return businessUnit;
    }

    public void setBusinessUnit(String businessUnit) {
        this.businessUnit = businessUnit;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(SourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getSourceUrlOrFilename() {
        return sourceUrlOrFilename;
    }

    public void setSourceUrlOrFilename(String sourceUrlOrFilename) {
        this.sourceUrlOrFilename = sourceUrlOrFilename;
    }

    public String getPageTitle() {
        return pageTitle;
    }

    public void setPageTitle(String pageTitle) {
        this.pageTitle = pageTitle;
    }

    public String getCleanedMarkdown() {
        return cleanedMarkdown;
    }

    public void setCleanedMarkdown(String cleanedMarkdown) {
        this.cleanedMarkdown = cleanedMarkdown;
    }

    public Integer getTokenEstimate() {
        return tokenEstimate;
    }

    public void setTokenEstimate(Integer tokenEstimate) {
        this.tokenEstimate = tokenEstimate;
    }

    public Boolean getSelectedForQa() {
        return selectedForQa;
    }

    public void setSelectedForQa(Boolean selectedForQa) {
        this.selectedForQa = selectedForQa;
    }

    public Instant getIngestedAt() {
        return ingestedAt;
    }

    public void setIngestedAt(Instant ingestedAt) {
        this.ingestedAt = ingestedAt;
    }

    public List<ContentChunk> getChunks() {
        return chunks;
    }

    public void setChunks(List<ContentChunk> chunks) {
        this.chunks = chunks;
    }
}
