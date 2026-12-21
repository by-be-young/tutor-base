package com.tutorbase.courseware.web;

import java.time.Instant;
import java.util.List;

import com.tutorbase.courseware.CoursewareFailures;
import com.tutorbase.courseware.draft.CoursewareDraftService;
import com.tutorbase.courseware.edit.CoursewareArticleEditingService;
import com.tutorbase.courseware.folder.CoursewareFolderService;
import com.tutorbase.courseware.layout.CoursewareLayoutService;
import com.tutorbase.courseware.layout.CoursewareTemplateService;
import com.tutorbase.courseware.media.CoursewareMediaService;
import com.tutorbase.courseware.publish.CoursewareArticleDeletionService;
import com.tutorbase.courseware.publish.CoursewareArticleInput;
import com.tutorbase.courseware.publish.CoursewarePublisher;
import com.tutorbase.courseware.query.CoursewareOverviewService;
import com.tutorbase.courseware.transfer.CoursewareTransferService;
import com.tutorbase.courseware.workspace.CoursewareWorkspaceService;
import com.tutorbase.identity.AccountPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 在线编辑器：布局注册表、篇目直读直存、导出导入与课件维护。 */
@RestController
@RequestMapping("/api/v1/admin/courseware")
public class CoursewareEditorController {

    private final CoursewareLayoutService layouts;
    private final CoursewareDraftService drafts;
    private final CoursewareTransferService transfers;
    private final CoursewareTemplateService templates;
    private final CoursewareWorkspaceService workspace;
    private final CoursewareOverviewService overview;
    private final CoursewareFolderService folders;
    private final CoursewareArticleDeletionService deletions;
    private final CoursewareMediaService media;
    private final CoursewareArticleEditingService editing;

    CoursewareEditorController(CoursewareLayoutService layouts, CoursewareDraftService drafts,
            CoursewareTransferService transfers, CoursewareTemplateService templates,
            CoursewareWorkspaceService workspace, CoursewareOverviewService overview,
            CoursewareFolderService folders, CoursewareArticleDeletionService deletions,
            CoursewareMediaService media, CoursewareArticleEditingService editing) {
        this.layouts = layouts;
        this.drafts = drafts;
        this.transfers = transfers;
        this.templates = templates;
        this.workspace = workspace;
        this.overview = overview;
        this.folders = folders;
        this.deletions = deletions;
        this.media = media;
        this.editing = editing;
    }

    @GetMapping("/workspace/manifest")
    ResponseEntity<WorkspaceManifestResponse> workspaceManifest(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam String subject) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(WorkspaceManifestResponse.from(workspace.manifest(teacherId(principal), subject)));
    }

    @GetMapping("/workspace/files")
    ResponseEntity<WorkspaceFilesResponse> workspaceFiles(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam String subject) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new WorkspaceFilesResponse(workspace.pull(teacherId(principal), subject)));
    }

    @PostMapping("/workspace/push")
    ResponseEntity<WorkspacePushResponse> workspacePush(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody WorkspacePushRequest request) {
        CoursewareWorkspaceService.PushResult result = workspace.push(
                teacherId(principal), request.subject(), request.baseVersion(),
                workspaceFiles(request.files()), request.deletedPaths());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(WorkspacePushResponse.from(result));
    }

    /** Agent 上传前预检：与 push 同一套规则，只返回 errors / warnings，不写库、不产生版本。 */
    @PostMapping("/workspace/validate")
    ResponseEntity<WorkspaceValidateResponse> workspaceValidate(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody WorkspaceValidateRequest request) {
        CoursewareWorkspaceService.ValidationReport report = workspace.validate(
                teacherId(principal), request.subject(), request.baseVersion(),
                workspaceFiles(request.files()), request.deletedPaths());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(WorkspaceValidateResponse.from(report));
    }

    private static List<CoursewareWorkspaceService.WorkspaceFile> workspaceFiles(List<WorkspaceFileRequest> files) {
        return files == null
                ? List.of()
                : files.stream()
                        .map(file -> new CoursewareWorkspaceService.WorkspaceFile(
                                file.logicalPath(), file.markdown(),
                                file.answers() == null
                                        ? null
                                        : file.answers().stream()
                                                .map(answer -> answer == null
                                                        ? new CoursewareArticleInput.CoursewareAnswerInput(null, null, false)
                                                        : new CoursewareArticleInput.CoursewareAnswerInput(
                                                                answer.questionId(), answer.answer(), answer.autoGrade()))
                                                .toList()))
                        .toList();
    }

    @GetMapping("/templates")
    ResponseEntity<List<TemplateResponse>> templates(@RequestParam(required = false) String subject) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(templates.list(subject).stream().map(TemplateResponse::from).toList());
    }

    @GetMapping("/templates/{templateId}")
    ResponseEntity<SkeletonResponse> template(@PathVariable long templateId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new SkeletonResponse(templates.markdown(templateId)));
    }

    @PostMapping("/templates")
    ResponseEntity<TemplateResponse> saveTemplate(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody SaveTemplateRequest request) {
        teacherId(principal);
        long id = templates.save(request.subject(), request.kind(), request.name(), request.markdown());
        return templates.list(request.subject()).stream()
                .filter(template -> template.id() == id)
                .findFirst()
                .map(template -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .body(TemplateResponse.from(template)))
                .orElseThrow(() -> new CoursewareFailures.NotFound("模板保存后不可见：" + id));
    }

    @DeleteMapping("/templates/{templateId}")
    ResponseEntity<Void> deleteTemplate(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long templateId) {
        teacherId(principal);
        templates.deactivate(templateId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping("/layouts")
    ResponseEntity<List<LayoutResponse>> layouts() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(layouts.active().stream().map(LayoutResponse::from).toList());
    }

    @GetMapping("/layouts/{layoutId}/skeleton")
    ResponseEntity<SkeletonResponse> skeleton(
            @PathVariable String layoutId,
            @RequestParam(defaultValue = "新课件") String title) {
        if (layouts.active().stream().noneMatch(layout -> layout.layoutId().equals(layoutId))) {
            throw new CoursewareFailures.NotFound("布局不存在或已停用：" + layoutId);
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new SkeletonResponse(CoursewareLayoutService.skeleton(title, layoutId)));
    }

    @GetMapping("/drafts")
    ResponseEntity<List<DraftSummaryResponse>> drafts(@AuthenticationPrincipal AccountPrincipal principal) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(drafts.list(teacherId(principal)).stream().map(DraftSummaryResponse::from).toList());
    }

    @GetMapping("/drafts/{articleId}")
    ResponseEntity<DraftResponse> draft(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long articleId) {
        CoursewareDraftService.Draft draft = drafts.get(teacherId(principal), articleId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new DraftResponse(draft.articleId(), draft.markdown(), draft.hasDraft()));
    }

    @PutMapping("/drafts/{articleId}")
    ResponseEntity<DraftResponse> saveDraft(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long articleId,
            @Valid @RequestBody SaveDraftRequest request) {
        CoursewareDraftService.Draft draft = drafts.save(teacherId(principal), articleId,
                request.legacyArticleId(), request.markdown(), request.logicalPath(), request.title());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new DraftResponse(draft.articleId(), draft.markdown(), draft.hasDraft()));
    }

    @PostMapping("/drafts")
    ResponseEntity<DraftResponse> createDraft(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody SaveDraftRequest request) {
        CoursewareDraftService.Draft draft = drafts.save(teacherId(principal), null,
                request.legacyArticleId(), request.markdown(), request.logicalPath(), request.title());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new DraftResponse(draft.articleId(), draft.markdown(), draft.hasDraft()));
    }

    @DeleteMapping("/drafts/{articleId}")
    ResponseEntity<Void> deleteDraft(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long articleId) {
        drafts.delete(teacherId(principal), articleId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/drafts/precheck")
    ResponseEntity<PrecheckResponse> precheck(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody SaveDraftRequest request) {
        List<String> errors = drafts.precheck(teacherId(principal), request.markdown());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new PrecheckResponse(errors.isEmpty(), errors));
    }

    @PostMapping("/drafts/publish")
    ResponseEntity<ReleaseResponse> publishDrafts(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody PublishDraftsRequest request) {
        CoursewarePublisher.Published published =
                drafts.publish(teacherId(principal), request.subject(), request.expectVersion());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ReleaseResponse.from(published));
    }

    @PostMapping("/articles")
    ResponseEntity<ArticleCreatedResponse> createArticle(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CreateArticleRequest request) {
        CoursewareArticleEditingService.Created created = editing.create(
                teacherId(principal), request.subject(), request.title(),
                request.logicalPath(), request.markdown());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ArticleCreatedResponse(created.articleId(), created.subject(), created.version()));
    }

    @GetMapping("/articles/{articleId}")
    ResponseEntity<ArticleContentResponse> readArticle(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long articleId) {
        CoursewareArticleEditingService.ArticleContent content =
                editing.read(teacherId(principal), articleId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ArticleContentResponse.from(content));
    }

    @PutMapping("/articles/{articleId}")
    ResponseEntity<ArticleSavedResponse> saveArticle(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long articleId,
            @Valid @RequestBody SaveArticleRequest request) {
        CoursewareArticleEditingService.SaveResult saved =
                editing.update(teacherId(principal), articleId, request.markdown());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ArticleSavedResponse(saved.articleId(), saved.subject(), saved.version()));
    }

    @PostMapping("/articles/{articleId}/move")
    ResponseEntity<MoveResponse> moveArticle(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long articleId,
            @Valid @RequestBody MoveRequest request) {
        CoursewareWorkspaceService.PublishedMove result =
                workspace.moveArticle(teacherId(principal), articleId, request.newLogicalPath());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new MoveResponse(result.subject(), result.version(), result.oldPath(), result.newPath()));
    }

    @DeleteMapping("/articles/{articleId}")
    ResponseEntity<DeleteArticleResponse> deleteArticle(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long articleId) {
        CoursewareArticleDeletionService.Deleted deleted = deletions.delete(teacherId(principal), articleId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(DeleteArticleResponse.from(deleted));
    }

    @GetMapping("/export")
    ResponseEntity<byte[]> export(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) List<Long> articleIds) {
        CoursewareTransferService.Export export =
                transfers.export(teacherId(principal), subject, articleIds);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(export.fileName()).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .cacheControl(CacheControl.noStore())
                .body(export.content());
    }

    @GetMapping("/media/check")
    ResponseEntity<MediaCheckResponse> checkMedia(@RequestParam String fileName) {
        CoursewareMediaService.Check check = media.check(fileName);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new MediaCheckResponse(check.exists(), check.fileName(), check.suggested(), check.url()));
    }

    @PostMapping(path = "/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<MediaUploadResponse> uploadMedia(
            @RequestParam("file") MultipartFile file,
            @RequestParam String fileName) throws java.io.IOException {
        if (file == null || file.isEmpty()) {
            throw new CoursewareFailures.Validation(List.of("请选择要插入的图片"));
        }
        CoursewareMediaService.Stored stored = media.upload(
                fileName, file.getBytes(), file.getContentType());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new MediaUploadResponse(stored.fileName(), stored.url(), stored.bytes()));
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<ImportReportResponse> importZip(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean overwrite) throws java.io.IOException {
        if (file == null || file.isEmpty()) {
            throw new CoursewareFailures.Validation(List.of("请上传 zip 文件"));
        }
        CoursewareTransferService.ImportReport report =
                transfers.importZip(teacherId(principal), file.getInputStream(), overwrite);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ImportReportResponse.from(report));
    }

    @GetMapping("/overview")
    ResponseEntity<OverviewResponse> overview(@AuthenticationPrincipal AccountPrincipal principal) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(OverviewResponse.from(overview.overview(teacherId(principal))));
    }

    @GetMapping("/articles")
    ResponseEntity<List<ArticleSummaryResponse>> articles(
            @AuthenticationPrincipal AccountPrincipal principal) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(overview.articles(teacherId(principal)).stream()
                        .map(ArticleSummaryResponse::from)
                        .toList());
    }

    @GetMapping("/folders")
    ResponseEntity<List<String>> folders(@AuthenticationPrincipal AccountPrincipal principal) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(folders.list(teacherId(principal)));
    }

    @PostMapping("/folders")
    ResponseEntity<FolderCreateResponse> createFolder(
            @AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CreateFolderRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new FolderCreateResponse(folders.create(teacherId(principal), request.path())));
    }

    private static long teacherId(AccountPrincipal principal) {
        if (principal == null) {
            throw new CoursewareFailures.Forbidden("未登录");
        }
        return principal.accountId();
    }

    record LayoutResponse(
            String layoutId,
            String name,
            String component,
            List<String> allowedBlocks,
            int version) {

        static LayoutResponse from(CoursewareLayoutService.Layout layout) {
            return new LayoutResponse(layout.layoutId(), layout.name(), layout.component(),
                    layout.allowedBlocks(), layout.version());
        }
    }

    record SkeletonResponse(String markdown) {
    }

    record TemplateResponse(long id, String subject, String kind, String name) {

        static TemplateResponse from(CoursewareTemplateService.Template template) {
            return new TemplateResponse(template.id(), template.subject(), template.kind(), template.name());
        }
    }

    record SaveTemplateRequest(
            String subject,
            @NotBlank String kind,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 1_048_576) String markdown) {
    }

    record WorkspaceEntryResponse(
            long articleId,
            Long legacyArticleId,
            String title,
            String series,
            String logicalPath,
            String contentHash,
            int questionCount) {

        static WorkspaceEntryResponse from(CoursewareWorkspaceService.Entry entry) {
            return new WorkspaceEntryResponse(entry.articleId(), entry.legacyArticleId(), entry.title(),
                    entry.series(), entry.logicalPath(), entry.contentHash(), entry.questionCount());
        }
    }

    record WorkspaceManifestResponse(
            long teacherId,
            String subject,
            int version,
            String contentHash,
            List<WorkspaceEntryResponse> entries) {

        static WorkspaceManifestResponse from(CoursewareWorkspaceService.Manifest manifest) {
            return new WorkspaceManifestResponse(manifest.teacherId(), manifest.subject(), manifest.version(),
                    manifest.contentHash(),
                    manifest.entries().stream().map(WorkspaceEntryResponse::from).toList());
        }
    }

    record WorkspaceFilesResponse(java.util.Map<String, String> files) {
    }

    record WorkspaceAnswerRequest(
            @NotBlank @Size(max = 200) String questionId,
            @jakarta.validation.constraints.NotNull @Size(max = 50_000) String answer,
            boolean autoGrade) {
    }

    record WorkspaceFileRequest(
            @NotBlank @Size(max = 500) String logicalPath,
            @NotBlank @Size(max = 1_048_576) String markdown,
            List<@Valid WorkspaceAnswerRequest> answers) {
    }

    record WorkspacePushRequest(
            @NotBlank @Size(max = 60) String subject,
            @jakarta.validation.constraints.NotNull Integer baseVersion,
            List<@Valid WorkspaceFileRequest> files,
            List<String> deletedPaths) {
    }

    record WorkspaceValidateRequest(
            @NotBlank @Size(max = 60) String subject,
            Integer baseVersion,
            List<@Valid WorkspaceFileRequest> files,
            List<String> deletedPaths) {
    }

    record WorkspaceValidationFileResponse(
            String logicalPath,
            int questionCount,
            int answerCount,
            List<String> warnings) {

        static WorkspaceValidationFileResponse from(CoursewareWorkspaceService.FileReport report) {
            return new WorkspaceValidationFileResponse(report.logicalPath(), report.questionCount(),
                    report.answerCount(), report.warnings());
        }
    }

    record WorkspaceValidateResponse(
            boolean ok,
            int currentVersion,
            List<String> errors,
            List<String> warnings,
            List<WorkspaceValidationFileResponse> files,
            List<String> changedPaths,
            List<String> deletedPaths) {

        static WorkspaceValidateResponse from(CoursewareWorkspaceService.ValidationReport report) {
            return new WorkspaceValidateResponse(report.ok(), report.currentVersion(), report.errors(),
                    report.warnings(), report.files().stream().map(WorkspaceValidationFileResponse::from).toList(),
                    report.changedPaths(), report.deletedPaths());
        }
    }

    record WorkspacePushResponse(
            int version,
            int articleCount,
            int changedCount,
            int deletedCount,
            List<String> changedPaths,
            List<String> deletedPaths) {

        static WorkspacePushResponse from(CoursewareWorkspaceService.PushResult result) {
            return new WorkspacePushResponse(result.version(), result.articleCount(), result.changedCount(),
                    result.deletedCount(), result.changedPaths(), result.deletedPaths());
        }
    }

    record SubjectOverviewResponse(
            String subject,
            int version,
            java.time.Instant publishedAt,
            int articleCount,
            int draftCount,
            int copiedCount,
            int shareCount) {

        static SubjectOverviewResponse from(CoursewareOverviewService.SubjectOverview subject) {
            return new SubjectOverviewResponse(subject.subject(), subject.version(), subject.publishedAt(),
                    subject.articleCount(), subject.draftCount(), subject.copiedCount(), subject.shareCount());
        }
    }

    record OverviewResponse(
            List<SubjectOverviewResponse> subjects,
            int pendingDrafts,
            int acquiredCount,
            int pendingUpdates,
            int unreadNotifications) {

        static OverviewResponse from(CoursewareOverviewService.Overview overview) {
            return new OverviewResponse(
                    overview.subjects().stream().map(SubjectOverviewResponse::from).toList(),
                    overview.pendingDrafts(), overview.acquiredCount(), overview.pendingUpdates(),
                    overview.unreadNotifications());
        }
    }

    record SaveDraftRequest(
            Long legacyArticleId,
            @NotBlank @Size(max = 1_048_576) String markdown,
            /** 目录树里选定的落点（含学科前缀与 .md）；为空表示由发布时推导。 */
            @Size(max = 500) @Pattern(regexp = "^$|^[^\\\\:]*\\.md$") String logicalPath,
            @Size(max = 200) String title) {
    }

    record DraftResponse(long articleId, String markdown, boolean hasDraft) {
    }

    record CreateArticleRequest(
            @NotBlank @Size(max = 200) String subject,
            @Size(max = 200) String title,
            @NotBlank @Size(max = 500) String logicalPath,
            @NotBlank @Size(max = 1_048_576) String markdown) {
    }

    record SaveArticleRequest(@NotBlank @Size(max = 1_048_576) String markdown) {
    }

    record ArticleContentResponse(
            long articleId,
            String subject,
            String title,
            String series,
            String logicalPath,
            String markdown,
            boolean published) {

        static ArticleContentResponse from(CoursewareArticleEditingService.ArticleContent content) {
            return new ArticleContentResponse(content.articleId(), content.subject(), content.title(),
                    content.series(), content.logicalPath(), content.markdown(), content.published());
        }
    }

    record ArticleSavedResponse(long articleId, String subject, int version) {
    }

    record ArticleCreatedResponse(long articleId, String subject, int version) {
    }

    record CreateFolderRequest(@NotBlank @Size(max = 500) String path) {
    }

    record FolderCreateResponse(List<String> created) {
    }

    record DeleteArticleResponse(
            long articleId,
            String subject,
            String title,
            String logicalPath,
            boolean wasPublished,
            int version,
            Instant deletedAt) {

        static DeleteArticleResponse from(CoursewareArticleDeletionService.Deleted deleted) {
            return new DeleteArticleResponse(deleted.articleId(), deleted.subject(), deleted.title(),
                    deleted.logicalPath(), deleted.wasPublished(), deleted.version(), deleted.deletedAt());
        }
    }

    record DraftSummaryResponse(
            long articleId,
            String title,
            String subject,
            String series,
            String logicalPath,
            int size,
            Instant updatedAt,
            boolean published) {

        static DraftSummaryResponse from(CoursewareDraftService.DraftSummary summary) {
            return new DraftSummaryResponse(summary.articleId(), summary.title(), summary.subject(),
                    summary.series(), summary.logicalPath(), summary.size(), summary.updatedAt(),
                    summary.published());
        }
    }

    record ArticleSummaryResponse(
            long articleId,
            Long legacyArticleId,
            String title,
            String subject,
            String series,
            String logicalPath,
            boolean published,
            boolean hasDraft,
            int size,
            int questionCount,
            Instant updatedAt,
            boolean contentMissing) {

        static ArticleSummaryResponse from(CoursewareOverviewService.ArticleSummary summary) {
            return new ArticleSummaryResponse(summary.articleId(), summary.legacyArticleId(),
                    summary.title(), summary.subject(), summary.series(), summary.logicalPath(),
                    summary.published(), summary.hasDraft(), summary.size(), summary.questionCount(),
                    summary.updatedAt(), summary.contentMissing());
        }
    }

    record PrecheckResponse(boolean ok, List<String> errors) {
    }

    record MediaCheckResponse(boolean exists, String fileName, String suggested, String url) {
    }

    record MediaUploadResponse(String fileName, String url, long bytes) {
    }

    record PublishDraftsRequest(
            @NotBlank @Size(max = 60) String subject,
            Integer expectVersion) {
    }

    record MoveRequest(
            @NotBlank @Size(max = 500) String newLogicalPath) {
    }

    record MoveResponse(String subject, int version, String oldPath, String newPath) {
    }

    record ReleaseResponse(
            long teacherId,
            String subject,
            int version,
            String contentHash,
            int articleCount,
            Instant publishedAt) {

        static ReleaseResponse from(CoursewarePublisher.Published published) {
            return new ReleaseResponse(published.teacherId(), published.subject(), published.version(),
                    published.contentHash(), published.articleCount(), published.publishedAt());
        }
    }

    record ImportItemResponse(String logicalPath, Long articleId, String status, String message) {

        static ImportItemResponse from(CoursewareTransferService.ImportItem item) {
            return new ImportItemResponse(item.logicalPath(), item.articleId(), item.status(), item.message());
        }
    }

    record ImportReportResponse(int imported, int overwritten, int skipped, List<ImportItemResponse> items) {

        static ImportReportResponse from(CoursewareTransferService.ImportReport report) {
            return new ImportReportResponse(report.imported(), report.overwritten(), report.skipped(),
                    report.items().stream().map(ImportItemResponse::from).toList());
        }
    }
}
