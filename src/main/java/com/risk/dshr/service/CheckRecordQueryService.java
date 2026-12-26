package com.risk.dshr.service;

import com.risk.dshr.entity.CheckFinding;
import com.risk.dshr.entity.CheckItem;
import com.risk.dshr.entity.CheckRecord;
import com.risk.dshr.repository.CheckRecordRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.CheckRecordDetailResponse;
import com.risk.dshr.service.dto.CheckRecordPageResponse;
import com.risk.dshr.service.dto.CheckRecordSummary;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class CheckRecordQueryService {

    private final CheckRecordRepository checkRecordRepository;

    public CheckRecordQueryService(CheckRecordRepository checkRecordRepository) {
        this.checkRecordRepository = checkRecordRepository;
    }

    /**
     * 查询历史记录。
     *
     * ADMIN 查询全部记录；
     * PUBLISHER 只能查询自己的记录。
     */
    public CheckRecordPageResponse findPage(
            CurrentUser currentUser,
            int page,
            int size
    ) {
        validatePageParameters(page, size);
        Objects.requireNonNull(currentUser, "当前用户不能为空");

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Page<CheckRecord> recordPage;

        if (currentUser.role().name().equals("ADMIN")) {
            recordPage = checkRecordRepository.findAll(pageable);
        } else {
            recordPage = checkRecordRepository.findByUserId(
                    currentUser.userId(),
                    pageable
            );
        }

        List<CheckRecordSummary> content = recordPage.getContent()
                .stream()
                .map(this::toSummary)
                .toList();

        return new CheckRecordPageResponse(
                recordPage.getNumber(),
                recordPage.getSize(),
                recordPage.getTotalElements(),
                recordPage.getTotalPages(),
                recordPage.isFirst(),
                recordPage.isLast(),
                content
        );
    }

    /**
     * 查询单条历史记录详情。
     *
     * ADMIN 可以查询任意记录；
     * PUBLISHER 只能查询自己的记录。
     * 不存在和越权访问统一返回 404。
     */
    public CheckRecordDetailResponse findDetail(
            CurrentUser currentUser,
            Long recordId
    ) {
        Objects.requireNonNull(currentUser, "当前用户不能为空");

        if (recordId == null || recordId <= 0) {
            throw new IllegalArgumentException("记录 ID 必须为正整数");
        }

        CheckRecord record;

        if (currentUser.role().name().equals("ADMIN")) {
            record = checkRecordRepository.findById(recordId)
                    .orElseThrow(this::notFound);
        } else {
            record = checkRecordRepository.findByIdAndUserId(
                            recordId,
                            currentUser.userId()
                    )
                    .orElseThrow(this::notFound);
        }

        return toDetail(record);
    }

    private CheckRecordSummary toSummary(CheckRecord record) {
        return new CheckRecordSummary(
                record.getId(),
                record.getDshVersion().getVersion(),
                record.getPluginCount(),
                record.getVerdict(),
                record.getAlgorithmVersion(),
                record.getDurationMs(),
                record.getCreatedAt()
        );
    }

    private CheckRecordDetailResponse toDetail(CheckRecord record) {
        List<CheckRecordDetailResponse.PluginItem> items =
                record.getItems().stream()
                        .map(this::toPluginItem)
                        .toList();

        List<CheckRecordDetailResponse.FindingItem> findings =
                record.getFindings().stream()
                        .map(this::toFindingItem)
                        .toList();

        return new CheckRecordDetailResponse(
                record.getId(),
                record.getDshVersion().getVersion(),
                record.getPluginCount(),
                record.getVerdict(),
                record.getParserVersion(),
                record.getAlgorithmVersion(),
                record.getInputSnapshot(),
                record.getConstraintSnapshot(),
                record.getDurationMs(),
                record.getCreatedAt(),
                items,
                findings
        );
    }

    private CheckRecordDetailResponse.PluginItem toPluginItem(CheckItem item) {
        var pluginVersion = item.getPluginVersion();

        return new CheckRecordDetailResponse.PluginItem(
                pluginVersion.getId(),
                pluginVersion.getPlugin().getName(),
                pluginVersion.getVersion(),
                pluginVersion.getPackageVersion()
        );
    }

    private CheckRecordDetailResponse.FindingItem toFindingItem(
            CheckFinding finding
    ) {
        return new CheckRecordDetailResponse.FindingItem(
                finding.getFindingType(),
                finding.getDependencyName(),
                finding.getSeverity(),
                finding.getEvidenceSnapshot(),
                finding.getMessage(),
                finding.getCreatedAt()
        );
    }

    private void validatePageParameters(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("page 不能小于 0");
        }

        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size 必须在 1 到 100 之间");
        }
    }

    private EntityNotFoundException notFound() {
        return new EntityNotFoundException("未找到该检查记录");
    }
}
