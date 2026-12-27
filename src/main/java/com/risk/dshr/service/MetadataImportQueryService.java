package com.risk.dshr.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.risk.dshr.entity.ImportBatch;
import com.risk.dshr.entity.ImportBatchDetail;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import com.risk.dshr.entity.enums.ImportDetailStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.ImportBatchDetailRepository;
import com.risk.dshr.repository.ImportBatchRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.MetadataImportBatchResponse;
import com.risk.dshr.service.dto.MetadataImportDetailResponse;
import com.risk.dshr.service.dto.MetadataImportErrorResponse;
import com.risk.dshr.service.dto.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@Service
public class MetadataImportQueryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ImportBatchRepository batchRepository;
    private final ImportBatchDetailRepository detailRepository;
    private final ObjectMapper objectMapper;

    public MetadataImportQueryService(
            ImportBatchRepository batchRepository,
            ImportBatchDetailRepository detailRepository,
            ObjectMapper objectMapper
    ) {
        this.batchRepository = batchRepository;
        this.detailRepository = detailRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * 分页查询导入批次。
     *
     * status 为空时查询全部状态。
     */
    @Transactional(readOnly = true)
    public PageResponse<MetadataImportBatchResponse> findBatches(
            CurrentUser currentUser,
            ImportBatchStatus status,
            int page,
            int size
    ) {
        requireAdmin(currentUser);
        validatePage(page, size);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("startedAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<ImportBatch> result = status == null
                ? batchRepository.findAll(pageable)
                : batchRepository.findByStatus(status, pageable);

        return PageResponse.from(
                result,
                MetadataImportBatchResponse::from
        );
    }

    /**
     * 查询单个批次详情。
     */
    @Transactional(readOnly = true)
    public MetadataImportBatchResponse findBatch(
            CurrentUser currentUser,
            Long batchId
    ) {
        requireAdmin(currentUser);
        validateId(batchId);

        ImportBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() ->
                        new EntityNotFoundException("导入批次不存在")
                );

        return MetadataImportBatchResponse.from(batch);
    }

    /**
     * 分页查询批次内的插件组明细。
     *
     * status 为空时查询全部明细。
     */
    @Transactional(readOnly = true)
    public PageResponse<MetadataImportDetailResponse> findDetails(
            CurrentUser currentUser,
            Long batchId,
            ImportDetailStatus status,
            int page,
            int size
    ) {
        requireAdmin(currentUser);
        validateId(batchId);
        validatePage(page, size);

        if (!batchRepository.existsById(batchId)) {
            throw new EntityNotFoundException("导入批次不存在");
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Order.asc("id"))
        );

        Page<ImportBatchDetail> result = status == null
                ? detailRepository.findByBatch_Id(batchId, pageable)
                : detailRepository.findByBatch_IdAndStatus(
                        batchId,
                        status,
                        pageable
                );

        return PageResponse.from(
                result,
                MetadataImportDetailResponse::from
        );
    }

    /**
     * 导出批次中的 FAILED 明细。
     *
     * format 仅允许 csv / json。
     * 导出内容只包含已持久化的错误字段，不读取或重放原始上传文件。
     */
    @Transactional(readOnly = true)
    public byte[] exportErrors(
            CurrentUser currentUser,
            Long batchId,
            String format
    ) {
        requireAdmin(currentUser);
        validateId(batchId);

        if (!batchRepository.existsById(batchId)) {
            throw new EntityNotFoundException("导入批次不存在");
        }

        String normalizedFormat = format == null
                ? "csv"
                : format.trim().toLowerCase(Locale.ROOT);

        if (!normalizedFormat.equals("csv")
                && !normalizedFormat.equals("json")) {
            throw new IllegalArgumentException(
                    "仅支持 csv 或 json 格式"
            );
        }

        List<MetadataImportErrorResponse> errors =
                detailRepository
                        .findByBatch_IdAndStatusOrderByIdAsc(
                                batchId,
                                ImportDetailStatus.FAILED
                        )
                        .stream()
                        .map(MetadataImportErrorResponse::from)
                        .toList();

        if (normalizedFormat.equals("json")) {
            try {
                return objectMapper
                        .writerWithDefaultPrettyPrinter()
                        .writeValueAsBytes(errors);
            } catch (JacksonException exception) {
                throw new IllegalStateException(
                        "生成错误明细 JSON 失败",
                        exception
                );
            }
        }

        return toCsv(errors);
    }

    private byte[] toCsv(
            List<MetadataImportErrorResponse> errors
    ) {
        StringBuilder csv = new StringBuilder();

        // UTF-8 BOM，便于 Excel 正确识别中文。
        csv.append('\uFEFF');

        csv.append("detailId,pluginName,pluginKey,recordNumber,")
                .append("status,errorCode,fieldPath,errorMessage,createdAt")
                .append("\r\n");

        for (MetadataImportErrorResponse error : errors) {
            csv.append(csvCell(error.detailId()))
                    .append(',')
                    .append(csvCell(error.pluginName()))
                    .append(',')
                    .append(csvCell(error.pluginKey()))
                    .append(',')
                    .append(csvCell(error.recordNumber()))
                    .append(',')
                    .append(csvCell("FAILED"))
                    .append(',')
                    .append(csvCell(error.errorCode()))
                    .append(',')
                    .append(csvCell(error.fieldPath()))
                    .append(',')
                    .append(csvCell(error.errorMessage()))
                    .append(',')
                    .append(csvCell(error.createdAt()))
                    .append("\r\n");
        }

        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * CSV 转义，并防止 Excel 将不可信文本解释为公式。
     */
    private String csvCell(Object value) {
        if (value == null) {
            return "";
        }

        String text = String.valueOf(value);

        String trimmed = text.stripLeading();

        if (!trimmed.isEmpty()) {
            char first = trimmed.charAt(0);

            if (first == '='
                    || first == '+'
                    || first == '-'
                    || first == '@'
                    || first == '\t'
                    || first == '\r') {
                text = "'" + text;
            }
        }

        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("需要管理员权限");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException(
                    "page 不能小于0"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size 必须在1到50之间"
            );
        }
    }

    private void validateId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "导入批次 ID 必须为正整数"
            );
        }
    }
}
