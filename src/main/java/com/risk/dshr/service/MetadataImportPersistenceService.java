package com.risk.dshr.service;

import com.risk.dshr.config.AdminBootstrapRunner;
import com.risk.dshr.entity.ImportBatch;
import com.risk.dshr.entity.ImportBatchDetail;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import com.risk.dshr.entity.enums.ImportDetailStatus;
import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.ImportBatchDetailRepository;
import com.risk.dshr.repository.ImportBatchRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.MetadataImportBatchResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class MetadataImportPersistenceService {

    private final ImportBatchRepository batchRepository;
    private final ImportBatchDetailRepository detailRepository;
    private final SysUserRepository sysUserRepository;
    private final AuditLogService auditLogService;

    public MetadataImportPersistenceService(
            ImportBatchRepository batchRepository,
            ImportBatchDetailRepository detailRepository,
            SysUserRepository sysUserRepository,
            AuditLogService auditLogService
    ) {
        this.batchRepository = batchRepository;
        this.detailRepository = detailRepository;
        this.sysUserRepository = sysUserRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Optional<MetadataImportBatchResponse> findByFileSha256(
            String fileSha256
    ) {
        return batchRepository.findByFileSha256(fileSha256)
                .map(MetadataImportBatchResponse::from);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ImportBatch createBatch(
            String fileName,
            ImportFileFormat fileFormat,
            String fileSha256,
            String datasetVersion
    ) {
        SysUser systemUser = findSystemUser();

        ImportBatch batch = new ImportBatch(
                fileName,
                fileFormat,
                fileSha256,
                datasetVersion,
                systemUser
        );

        return batchRepository.saveAndFlush(batch);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveDetail(
            Long batchId,
            String pluginKey,
            String pluginName,
            Integer recordNumber,
            ImportDetailStatus status,
            String errorCode,
            String fieldPath,
            String errorMessage
    ) {
        ImportBatch batch = findBatch(batchId);

        ImportBatchDetail detail = new ImportBatchDetail(
                batch,
                normalizePluginKey(pluginKey),
                normalizePluginName(pluginName),
                recordNumber,
                status,
                normalizeOptional(errorCode, 60),
                normalizeOptional(fieldPath, 500),
                normalizeOptional(errorMessage, 1000)
        );

        detailRepository.save(detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MetadataImportBatchResponse finishBatch(
            Long batchId,
            int totalPlugins,
            int successCount,
            int skippedCount,
            int failedCount,
            boolean forceFailed
    ) {
        ImportBatch batch = findBatch(batchId);

        if (forceFailed && totalPlugins == 0) {
            batch.markFailed();
        } else {
            batch.finish(
                    totalPlugins,
                    successCount,
                    skippedCount,
                    failedCount
            );
        }

        batchRepository.save(batch);

        SysUser systemUser = findSystemUser();

        CurrentUser currentUser = new CurrentUser(
                systemUser.getId(),
                systemUser.getUsername(),
                UserRole.PUBLISHER
        );

        auditLogService.record(
                currentUser,
                "METADATA.IMPORT",
                "IMPORT_BATCH",
                batchId,
                buildSummary(
                        batch.getStatus(),
                        totalPlugins,
                        successCount,
                        skippedCount,
                        failedCount
                )
        );

        return MetadataImportBatchResponse.from(batch);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markBatchFailed(
            Long batchId,
            String reason
    ) {
        ImportBatch batch = findBatch(batchId);
        batch.markFailed();
        batchRepository.save(batch);

        SysUser systemUser = findSystemUser();

        CurrentUser currentUser = new CurrentUser(
                systemUser.getId(),
                systemUser.getUsername(),
                UserRole.PUBLISHER
        );

        auditLogService.record(
                currentUser,
                "METADATA.IMPORT",
                "IMPORT_BATCH",
                batchId,
                "导入批次异常终止：" + normalizeOptional(reason, 1500)
        );
    }

    @Transactional(readOnly = true)
    public MetadataImportBatchResponse getBatchResponse(Long batchId) {
        return MetadataImportBatchResponse.from(findBatch(batchId));
    }

    @Transactional(readOnly = true)
    public Long getSystemUserId() {
        return findSystemUser().getId();
    }

    private ImportBatch findBatch(Long batchId) {
        return batchRepository.findById(batchId)
                .orElseThrow(() ->
                        new EntityNotFoundException("导入批次不存在")
                );
    }

    private SysUser findSystemUser() {
        return sysUserRepository.findByUsername(
                AdminBootstrapRunner.SYSTEM_METADATA_IMPORT_USERNAME
        ).orElseThrow(() ->
                new IllegalStateException(
                        "系统元数据导入账号不存在，请检查启动初始化配置"
                )
        );
    }

    private String normalizePluginKey(String value) {
        if (value == null || value.isBlank()) {
            return "__UNKNOWN__";
        }
        return value.length() <= 600 ? value : value.substring(0, 600);
    }

    private String normalizePluginName(String value) {
        if (value == null || value.isBlank()) {
            return "未知插件";
        }
        return value.length() <= 150 ? value : value.substring(0, 150);
    }

    private String normalizeOptional(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();
        return normalized.length() <= maxLength
                ? normalized
                : normalized.substring(0, maxLength);
    }

    private String buildSummary(
            ImportBatchStatus status,
            int total,
            int success,
            int skipped,
            int failed
    ) {
        return "批次状态=" + status
                + "，插件组总数=" + total
                + "，成功=" + success
                + "，跳过=" + skipped
                + "，失败=" + failed;
    }
}
