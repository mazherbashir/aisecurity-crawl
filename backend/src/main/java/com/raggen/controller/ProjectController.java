package com.raggen.controller;

import com.raggen.dto.*;
import com.raggen.model.*;
import com.raggen.repository.ContentChunkRepository;
import com.raggen.repository.CrawledPageRepository;
import com.raggen.repository.ProjectRepository;
import com.raggen.repository.QAPairRepository;
import com.raggen.service.*;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectRepository projectRepository;
    private final CrawledPageRepository crawledPageRepository;
    private final ContentChunkRepository contentChunkRepository;
    private final QAPairRepository qaPairRepository;
    private final CrawlerService crawlerService;
    private final DocumentParserService documentParserService;
    private final LlmGeneratorService llmGeneratorService;
    private final PromptfooExportService promptfooExportService;

    public ProjectController(
            ProjectRepository projectRepository,
            CrawledPageRepository crawledPageRepository,
            ContentChunkRepository contentChunkRepository,
            QAPairRepository qaPairRepository,
            CrawlerService crawlerService,
            DocumentParserService documentParserService,
            LlmGeneratorService llmGeneratorService,
            PromptfooExportService promptfooExportService
    ) {
        this.projectRepository = projectRepository;
        this.crawledPageRepository = crawledPageRepository;
        this.contentChunkRepository = contentChunkRepository;
        this.qaPairRepository = qaPairRepository;
        this.crawlerService = crawlerService;
        this.documentParserService = documentParserService;
        this.llmGeneratorService = llmGeneratorService;
        this.promptfooExportService = promptfooExportService;
    }

    @GetMapping
    public List<ProjectResponse> listProjects() {
        return projectRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toProjectResponse)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse createProject(@Valid @RequestBody CreateProjectRequest request) {
        Project project = new Project(request.name().trim(), request.baseUrl() != null ? request.baseUrl().trim() : null);
        Project saved = projectRepository.save(project);
        return toProjectResponse(saved);
    }

    @GetMapping("/{id}")
    public ProjectResponse getProject(@PathVariable UUID id) {
        return toProjectResponse(findProjectOrThrow(id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProject(@PathVariable UUID id) {
        Project project = findProjectOrThrow(id);
        projectRepository.delete(project);
    }

    @PostMapping("/{id}/crawl")
    public CrawlResponse startCrawl(@PathVariable UUID id, @Valid @RequestBody CrawlRequest request) {
        Project project = findProjectOrThrow(id);
        return crawlerService.crawl(project, request);
    }

    @PostMapping(value = "/{id}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<PageResponse> uploadDocuments(
            @PathVariable UUID id,
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "businessUnit", defaultValue = "General") String businessUnit
    ) throws IOException {
        Project project = findProjectOrThrow(id);
        return documentParserService.parseAndSave(project, files, businessUnit);
    }

    @GetMapping("/{id}/pages")
    @Transactional(readOnly = true)
    public List<PageResponse> listPages(@PathVariable UUID id) {
        findProjectOrThrow(id);
        return crawledPageRepository.findByProjectIdOrderByIngestedAtDesc(id).stream()
                .map(page -> new PageResponse(
                        page.getId(),
                        id,
                        page.getBusinessUnit(),
                        page.getSourceType(),
                        page.getSourceUrlOrFilename(),
                        page.getPageTitle(),
                        page.getCleanedMarkdown(),
                        page.getTokenEstimate(),
                        (int) contentChunkRepository.countByPageId(page.getId()),
                        Boolean.TRUE.equals(page.getSelectedForQa()),
                        page.getIngestedAt()
                ))
                .toList();
    }

    @GetMapping("/{id}/estimate")
    public CostEstimateResponse estimate(@PathVariable UUID id) {
        findProjectOrThrow(id);
        return llmGeneratorService.estimateCost(id);
    }

    @PostMapping("/{id}/generate-qa")
    public GenerateQaResponse generateQa(@PathVariable UUID id, @Valid @RequestBody(required = false) GenerateQaRequest request) {
        Project project = findProjectOrThrow(id);
        GenerateQaRequest effective = request != null ? request : new GenerateQaRequest("GEMINI", null, 3);
        return llmGeneratorService.generateQaPairs(project, effective);
    }

    @GetMapping("/{id}/qa")
    @Transactional(readOnly = true)
    public List<QaPairResponse> listQaPairs(
            @PathVariable UUID id,
            @RequestParam(required = false) List<String> businessUnit,
            @RequestParam(required = false) List<QaCategory> category,
            @RequestParam(required = false) List<QaStatus> status
    ) {
        findProjectOrThrow(id);
        Set<String> buFilter = businessUnit != null ? new HashSet<>(businessUnit) : Set.of();
        Set<QaCategory> catFilter = category != null ? new HashSet<>(category) : Set.of();
        Set<QaStatus> statusFilter = status != null ? new HashSet<>(status) : Set.of();

        return qaPairRepository.findByProjectId(id).stream()
                .filter(qa -> buFilter.isEmpty() || buFilter.contains(qa.getBusinessUnit()))
                .filter(qa -> catFilter.isEmpty() || catFilter.contains(qa.getCategory()))
                .filter(qa -> statusFilter.isEmpty() || statusFilter.contains(qa.getStatus()))
                .map(LlmGeneratorService::toResponse)
                .toList();
    }

    @PatchMapping("/{id}/qa")
    @Transactional
    public List<QaPairResponse> patchQaPairs(@PathVariable UUID id, @RequestBody UpdateQaPairRequest request) {
        findProjectOrThrow(id);

        // Bulk status update when ids list is provided
        if (request.ids() != null && !request.ids().isEmpty()) {
            List<QAPair> pairs = qaPairRepository.findAllById(request.ids());
            List<QaPairResponse> updated = new ArrayList<>();
            for (QAPair pair : pairs) {
                if (!pair.getProject().getId().equals(id)) {
                    continue;
                }
                applyUpdates(pair, request);
                updated.add(LlmGeneratorService.toResponse(qaPairRepository.save(pair)));
            }
            return updated;
        }

        if (request.id() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Either 'id' or 'ids' must be provided");
        }
        QAPair pair = findQaOrThrow(id, request.id());
        applyUpdates(pair, request);
        return List.of(LlmGeneratorService.toResponse(qaPairRepository.save(pair)));
    }

    @PatchMapping("/{id}/qa/{qaId}")
    @Transactional
    public QaPairResponse updateSingleQaPair(
            @PathVariable UUID id,
            @PathVariable UUID qaId,
            @RequestBody UpdateQaPairRequest request
    ) {
        findProjectOrThrow(id);
        QAPair pair = findQaOrThrow(id, qaId);
        applyUpdates(pair, request);
        return LlmGeneratorService.toResponse(qaPairRepository.save(pair));
    }

    @DeleteMapping("/{id}/qa")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteQaPairs(@PathVariable UUID id, @RequestParam List<UUID> qaIds) {
        findProjectOrThrow(id);
        List<QAPair> pairs = qaPairRepository.findAllById(qaIds).stream()
                .filter(p -> p.getProject().getId().equals(id))
                .toList();
        qaPairRepository.deleteAll(pairs);
    }

    @DeleteMapping("/{id}/qa/{qaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteSingleQaPair(@PathVariable UUID id, @PathVariable UUID qaId) {
        findProjectOrThrow(id);
        QAPair pair = findQaOrThrow(id, qaId);
        qaPairRepository.delete(pair);
    }

    @GetMapping("/{id}/export/promptfoo-csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportPromptfooCsv(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean includeAll
    ) throws IOException {
        Project project = findProjectOrThrow(id);
        String csv = promptfooExportService.exportProjectCsv(id, includeAll);
        String safeName = project.getName().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        String filename = (safeName.isBlank() ? "promptfoo-eval" : safeName) + "-promptfoo.csv";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv; charset=utf-8"));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());

        return new ResponseEntity<>(csv.getBytes(StandardCharsets.UTF_8), headers, HttpStatus.OK);
    }

    @GetMapping("/{id}/export/bot-knowledge-json")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportBotKnowledgeJson(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean includeAll
    ) {
        Project project = findProjectOrThrow(id);
        String json = promptfooExportService.exportProjectBotKnowledgeJson(id, includeAll);
        String safeName = project.getName().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        String filename = (safeName.isBlank() ? "bot-knowledge" : safeName) + "-bot-knowledge.json";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());

        return new ResponseEntity<>(json.getBytes(StandardCharsets.UTF_8), headers, HttpStatus.OK);
    }

    private void applyUpdates(QAPair pair, UpdateQaPairRequest request) {
        if (request.businessUnit() != null && !request.businessUnit().isBlank()) {
            pair.setBusinessUnit(request.businessUnit().trim());
        }
        if (request.category() != null) {
            pair.setCategory(request.category());
        }
        if (request.question() != null && !request.question().isBlank()) {
            pair.setQuestion(request.question().trim());
        }
        if (request.expectedAnswer() != null) {
            pair.setExpectedAnswer(request.expectedAnswer().trim());
        }
        if (request.assertionType() != null) {
            pair.setAssertionType(request.assertionType());
        }
        if (request.promptfooExpected() != null) {
            pair.setPromptfooExpected(request.promptfooExpected().trim());
        }
        if (request.sourceUrl() != null) {
            pair.setSourceUrl(request.sourceUrl().trim());
        }
        if (request.status() != null) {
            pair.setStatus(request.status());
        }
    }

    private Project findProjectOrThrow(UUID id) {
        return projectRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + id));
    }

    private QAPair findQaOrThrow(UUID projectId, UUID qaId) {
        QAPair pair = qaPairRepository.findById(qaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Q&A pair not found: " + qaId));
        if (!pair.getProject().getId().equals(projectId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Q&A pair does not belong to project: " + projectId);
        }
        return pair;
    }

    private ProjectResponse toProjectResponse(Project project) {
        UUID id = project.getId();
        return new ProjectResponse(
                id,
                project.getName(),
                project.getBaseUrl(),
                project.getCreatedAt(),
                crawledPageRepository.countByProjectId(id),
                qaPairRepository.countByProjectId(id),
                qaPairRepository.countByProjectIdAndStatus(id, QaStatus.APPROVED)
        );
    }
}
