package com.raggen.model;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "qa_pairs")
public class QAPair {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chunk_id")
    private ContentChunk chunk;

    @Column(name = "business_unit", nullable = false, length = 128)
    private String businessUnit = "General";

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 32)
    private QaCategory category = QaCategory.FACTUAL;

    @Column(name = "question", columnDefinition = "TEXT", nullable = false)
    private String question;

    @Column(name = "expected_answer", columnDefinition = "TEXT", nullable = false)
    private String expectedAnswer;

    @Enumerated(EnumType.STRING)
    @Column(name = "assertion_type", nullable = false, length = 32)
    private AssertionType assertionType = AssertionType.LLM_RUBRIC;

    @Column(name = "promptfoo_expected", columnDefinition = "TEXT", nullable = false)
    private String promptfooExpected;

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private QaStatus status = QaStatus.PENDING;

    public QAPair() {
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

    public ContentChunk getChunk() {
        return chunk;
    }

    public void setChunk(ContentChunk chunk) {
        this.chunk = chunk;
    }

    public String getBusinessUnit() {
        return businessUnit;
    }

    public void setBusinessUnit(String businessUnit) {
        this.businessUnit = businessUnit;
    }

    public QaCategory getCategory() {
        return category;
    }

    public void setCategory(QaCategory category) {
        this.category = category;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getExpectedAnswer() {
        return expectedAnswer;
    }

    public void setExpectedAnswer(String expectedAnswer) {
        this.expectedAnswer = expectedAnswer;
    }

    public AssertionType getAssertionType() {
        return assertionType;
    }

    public void setAssertionType(AssertionType assertionType) {
        this.assertionType = assertionType;
    }

    public String getPromptfooExpected() {
        return promptfooExpected;
    }

    public void setPromptfooExpected(String promptfooExpected) {
        this.promptfooExpected = promptfooExpected;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public QaStatus getStatus() {
        return status;
    }

    public void setStatus(QaStatus status) {
        this.status = status;
    }
}
