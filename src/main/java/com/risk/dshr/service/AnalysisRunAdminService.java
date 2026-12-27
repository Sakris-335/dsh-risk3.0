package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@Service
public class AnalysisRunAdminService {

    private static final int MAX_PAGE_SIZE = 50;

    private static final String PARSER_VERSION = "1.0.0";
    private static final String ALGORITHM_VERSION = "M4-1.0.0";

    private static final String CURRENT_DATASET_VERSION =
            "CURRENT_PUBLISHED_DATA";

    private final AnalysisRunRepository analysisRunRepository;
    private final ConstraintConflictRepository conflictRepository;
    private final ConstraintConflictMemberRepository memberRepository;
    private final ImportBatchRepository importBatchRepository;
    private final SysUserRepository sysUserRepository;

    private final AuditLogService auditLogService;
    private final AnalysisRunAsyncExecutor asyncExecutor;

    private final TransactionTemplate transactionTemplate;

    public AnalysisRunAdminService(
            AnalysisRunRepository analysisRunRepository,
            ConstraintConflictRepository conflictRepository,
            ConstraintConflictMemberRepository memberRepository,
            ImportBatchRepository importBatchRepository,
            SysUserRepository sysUserRepository,
            AuditLogService auditLogService,
            AnalysisRunAsyncExecutor asyncExecutor,
            PlatformTransactionManager transactionManager
    ) {
        this.analysisRunRepository = analysisRunRepository;
        this.conflictRepository = conflictRepository;
        this.memberRepository = memberRepository;
        this.importBatchRepository = importBatchRepository;
        this.sysUserRepository = sysUserRepository;
        this.auditLogService = auditLogService;
        this.asyncExecutor = asyncExecutor;

        this.transactionTemplate =
                new TransactionTemplate(transactionManager);
    }

    /**
     * 创建并启动分析任务。
     *
     * importBatchId 为空：
     * 分析当前正式准入数据。
     *
     * importBatchId 非空：
     * 分析指定的已完成或部分成功导入批次。
     */
    public AnalysisRunResponse start(
            CurrentUser currentUser,
            AnalysisRunCreateRequest request
    ) {
        requireAdmin(currentUser);

        if (request == null) {
            throw new IllegalArgumentException("分析任务请求不能为空");
        }

        AnalysisRunResponse created =
                transactionTemplate.execute(status -> {

                    SysUser admin = sysUserRepository.findById(
                            currentUser.userId()
                    ).orElseThrow(() ->
                            new EntityNotFoundException("管理员账号不存在")
                    );

                    ImportBatch batch = null;

                    if (request.importBatchId() != null) {
                        batch = importBatchRepository
                                .findById(request.importBatchId())
                                .orElseThrow(() ->
                                        new EntityNotFoundException(
                                                "导入批次不存在"
                                        )
                                );

                        if (batch.getStatus() != ImportBatchStatus.COMPLETED
                                && batch.getStatus() != ImportBatchStatus.PARTIAL) {
                            throw new IllegalArgumentException(
                                    "只能分析已完成或部分成功的导入批次"
                            );
                        }
                    }

                    String datasetVersion = resolveDatasetVersion(batch);

                    AnalysisRun run = new AnalysisRun(
                            datasetVersion,
                            PARSER_VERSION,
                            ALGORITHM_VERSION,
                            admin,
                            batch
                    );

                    AnalysisRun saved =
                            analysisRunRepository.saveAndFlush(run);

                    auditLogService.record(
                            currentUser,
                            "ANALYSIS.START",
                            "ANALYSIS_RUN",
                            saved.getId(),
                            batch == null
                                    ? "启动正式准入数据全量分析"
                                    : "启动指定导入批次分析，batchId="
                                            + batch.getId()
                    );

                    return AnalysisRunResponse.from(saved);
                });

        if (created == null || created.id() == null) {
            throw new IllegalStateException("分析任务创建失败");
        }

        /*
         * TransactionTemplate.execute 已经提交事务。
         * 此时再调用异步代理，后台线程一定能读取到任务。
         */
        try {
            asyncExecutor.execute(created.id());

        } catch (RuntimeException exception) {
            /*
             * 线程池拒绝任务时不能让任务永久停留在 PENDING。
             * 将其标记为 FAILED，并记录调度失败审计。
             */
            return markQueueRejected(
                    currentUser,
                    created.id(),
                    exception
            );
        }

        return created;
    }

    /**
     * 分页查询分析任务。
     */
    public PageResponse<AnalysisRunResponse> findRuns(
            CurrentUser currentUser,
            int page,
            int size
    ) {
        requireAdmin(currentUser);
        validatePage(page, size);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<AnalysisRun> result =
                analysisRunRepository.findAllByOrderByCreatedAtDesc(
                        pageable
                );

        return PageResponse.from(
                result,
                AnalysisRunResponse::from
        );
    }

    /**
     * 查询分析任务详情。
     */
    public AnalysisRunResponse findRun(
            CurrentUser currentUser,
            Long analysisRunId
    ) {
        requireAdmin(currentUser);
        validateId(analysisRunId, "分析任务");

        AnalysisRun run = analysisRunRepository
                .findById(analysisRunId)
                .orElseThrow(() ->
                        new EntityNotFoundException("分析任务不存在")
                );

        return AnalysisRunResponse.from(run);
    }

    /**
     * 分页查询指定分析任务的冲突候选。
     *
     * status 为空表示查询全部状态。
     */
    public PageResponse<ConstraintConflictSummaryResponse> findConflicts(
            CurrentUser currentUser,
            Long analysisRunId,
            ConstraintConflictStatus status,
            int page,
            int size
    ) {
        requireAdmin(currentUser);
        validateId(analysisRunId, "分析任务");
        validatePage(page, size);

        if (!analysisRunRepository.existsById(analysisRunId)) {
            throw new EntityNotFoundException("分析任务不存在");
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<ConstraintConflict> result;

        if (status == null) {
            result = conflictRepository
                    .findByAnalysisRun_IdOrderByCreatedAtDesc(
                            analysisRunId,
                            pageable
                    );
        } else {
            result = conflictRepository
                    .findByAnalysisRun_IdAndStatusOrderByCreatedAtDesc(
                            analysisRunId,
                            status,
                            pageable
                    );
        }

        return PageResponse.from(
                result,
                ConstraintConflictSummaryResponse::from
        );
    }

    /**
     * 查询冲突候选详情及其 MUS 成员证据。
     */
    public ConstraintConflictResponse findConflict(
            CurrentUser currentUser,
            Long analysisRunId,
            Long conflictId
    ) {
        requireAdmin(currentUser);
        validateId(analysisRunId, "分析任务");
        validateId(conflictId, "冲突候选");

        if (!analysisRunRepository.existsById(analysisRunId)) {
            throw new EntityNotFoundException("分析任务不存在");
        }

        ConstraintConflict conflict = conflictRepository
                .findById(conflictId)
                .orElseThrow(() ->
                        new EntityNotFoundException("冲突候选不存在")
                );

        if (conflict.getAnalysisRun() == null
                || !analysisRunId.equals(
                        conflict.getAnalysisRun().getId()
                )) {
            throw new EntityNotFoundException("冲突候选不存在");
        }

        List<ConstraintConflictMemberResponse> members =
                memberRepository.findDetailsByConflictId(conflictId)
                        .stream()
                        .map(ConstraintConflictMemberResponse::from)
                        .toList();

        return ConstraintConflictResponse.from(
                conflict,
                members
        );
    }

    private AnalysisRunResponse markQueueRejected(
            CurrentUser currentUser,
            Long analysisRunId,
            RuntimeException exception
    ) {
        return transactionTemplate.execute(status -> {
            AnalysisRun run = analysisRunRepository
                    .findById(analysisRunId)
                    .orElseThrow(() ->
                            new EntityNotFoundException("分析任务不存在")
                    );

            if (run.getStatus() == AnalysisRunStatus.PENDING) {
                run.markRunning();

                run.finish(
                        AnalysisRunStatus.FAILED,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        "分析任务执行队列拒绝调度："
                                + safeMessage(exception)
                );

                analysisRunRepository.saveAndFlush(run);
            }

            auditLogService.record(
                    currentUser,
                    "ANALYSIS.SCHEDULE_FAILED",
                    "ANALYSIS_RUN",
                    analysisRunId,
                    "分析任务未能进入执行队列"
            );

            return AnalysisRunResponse.from(run);
        });
    }

    private String resolveDatasetVersion(ImportBatch batch) {
        if (batch == null) {
            return CURRENT_DATASET_VERSION;
        }

        String datasetVersion = batch.getDatasetVersion();

        if (datasetVersion == null || datasetVersion.isBlank()) {
            return "IMPORT_BATCH_" + batch.getId();
        }

        return datasetVersion.trim();
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("需要管理员权限");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("page 不能小于0");
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size 必须在1到50之间"
            );
        }
    }

    private void validateId(Long id, String name) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    name + " ID 必须为正整数"
            );
        }
    }

    private String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();

        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }

        return message.length() <= 1000
                ? message
                : message.substring(0, 1000);
    }
}