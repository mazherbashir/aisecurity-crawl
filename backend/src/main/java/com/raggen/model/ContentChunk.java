package com.raggen.model;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "content_chunks")
public class ContentChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "page_id", nullable = false)
    private CrawledPage page;

    @Column(name = "chunk_index", nullable = false)
    private Integer chunkIndex;

    @Column(name = "section_heading", length = 512)
    private String sectionHeading;

    @Column(name = "content", columnDefinition = "TEXT", nullable = false)
    private String content;

    @Column(name = "token_estimate", nullable = false)
    private Integer tokenEstimate = 0;

    @OneToMany(mappedBy = "chunk", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<QAPair> qaPairs = new ArrayList<>();

    public ContentChunk() {
    }

    public ContentChunk(CrawledPage page, Integer chunkIndex, String sectionHeading, String content, Integer tokenEstimate) {
        this.page = page;
        this.chunkIndex = chunkIndex;
        this.sectionHeading = sectionHeading;
        this.content = content;
        this.tokenEstimate = tokenEstimate;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public CrawledPage getPage() {
        return page;
    }

    public void setPage(CrawledPage page) {
        this.page = page;
    }

    public Integer getChunkIndex() {
        return chunkIndex;
    }

    public void setChunkIndex(Integer chunkIndex) {
        this.chunkIndex = chunkIndex;
    }

    public String getSectionHeading() {
        return sectionHeading;
    }

    public void setSectionHeading(String sectionHeading) {
        this.sectionHeading = sectionHeading;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Integer getTokenEstimate() {
        return tokenEstimate;
    }

    public void setTokenEstimate(Integer tokenEstimate) {
        this.tokenEstimate = tokenEstimate;
    }

    public List<QAPair> getQaPairs() {
        return qaPairs;
    }

    public void setQaPairs(List<QAPair> qaPairs) {
        this.qaPairs = qaPairs;
    }
}
