package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.service.MetadataImportService;
import com.risk.dshr.service.dto.MetadataImportBatchResponse;
import com.risk.dshr.service.dto.MetadataImportRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Locale;

/**
 * 管理员元数据文件导入接口。
 *
 * POST /api/v1/admin/metadata-imports
 *
 * multipart/form-data:
 * file: CSV 或 JSON 文件
 *
 * 权限：
 * 由 SecurityConfig 的 /api/v1/admin/** 规则统一限制 ADMIN。
 */
@RestController
@RequestMapping("/api/v1/admin/metadata-imports")
public class MetadataImportController {

    private static final int ERROR_BAD_REQUEST = 400;
    private static final int ERROR_UNSUPPORTED_FORMAT = 415;
    private static final int ERROR_FILE_TOO_LARGE = 413;

    private static final long DEFAULT_MAX_FILE_SIZE =
            10L * 1024 * 1024;

    private final MetadataImportService metadataImportService;

    private final long maxFileSize;

    public MetadataImportController(
            MetadataImportService metadataImportService,
            @Value("${dsh.metadata-import.max-file-size:"
                    + DEFAULT_MAX_FILE_SIZE + "}")
            long maxFileSize
    ) {
        this.metadataImportService = metadataImportService;
        this.maxFileSize = maxFileSize;
    }

    /**
     * 上传并导入插件元数据文件。
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<MetadataImportBatchResponse>>
    importMetadata(
            @RequestParam("file") MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    ERROR_BAD_REQUEST,
                    "请选择非空的元数据文件"
            );
        }

        if (file.getSize() > maxFileSize) {
            return error(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    ERROR_FILE_TOO_LARGE,
                    "上传文件超过大小限制，最大允许 "
                            + formatSize(maxFileSize)
            );
        }

        String fileName = normalizeFileName(
                file.getOriginalFilename()
        );

        if (fileName == null) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    ERROR_BAD_REQUEST,
                    "上传文件名无效"
            );
        }

        ImportFileFormat fileFormat = detectFormat(fileName);

        if (fileFormat == null) {
            return error(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    ERROR_UNSUPPORTED_FORMAT,
                    "不支持的文件格式，仅支持 CSV 和 JSON"
            );
        }

        final String content;

        try {
            byte[] bytes = file.getBytes();

            content = decodeUtf8(bytes);

        } catch (CharacterCodingException exception) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    ERROR_BAD_REQUEST,
                    "文件必须使用 UTF-8 编码"
            );

        } catch (IOException exception) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    ERROR_BAD_REQUEST,
                    "读取上传文件失败"
            );
        }

        if (content.isBlank()) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    ERROR_BAD_REQUEST,
                    "上传文件内容不能为空"
            );
        }

        if (!matchesContent(fileFormat, content)) {
            return error(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    ERROR_UNSUPPORTED_FORMAT,
                    "文件扩展名与实际内容格式不匹配"
            );
        }

        MetadataImportRequest request =
                new MetadataImportRequest(
                        fileName,
                        fileFormat,
                        content
                );

        MetadataImportBatchResponse result =
                metadataImportService.importMetadata(request);

        return ResponseEntity.ok(
                ApiResponse.success(result)
        );
    }

    /**
     * 规范化上传文件名。
     *
     * 不使用客户端提供的路径信息，避免路径穿越。
     */
    private String normalizeFileName(String originalFilename) {
        if (originalFilename == null
                || originalFilename.isBlank()) {
            return null;
        }

        String normalized = originalFilename
                .replace('\\', '/');

        normalized = Paths.get(normalized)
                .getFileName()
                .toString()
                .trim();

        if (normalized.isBlank()
                || normalized.length() > 255) {
            return null;
        }

        return normalized;
    }

    /**
     * 根据文件扩展名识别格式。
     */
    private ImportFileFormat detectFormat(String fileName) {
        String lowerName = fileName.toLowerCase(Locale.ROOT);

        if (lowerName.endsWith(".csv")) {
            return ImportFileFormat.CSV;
        }

        if (lowerName.endsWith(".json")) {
            return ImportFileFormat.JSON;
        }

        return null;
    }

    /**
     * 严格按 UTF-8 解码。
     *
     * UTF-8 BOM 会在解码后移除，避免影响 CSV 首列表头
     * 或 JSON 根节点解析。
     */
    private String decodeUtf8(byte[] bytes)
            throws CharacterCodingException {

        String content = StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();

        if (!content.isEmpty()
                && content.charAt(0) == '\uFEFF') {
            content = content.substring(1);
        }

        return content;
    }

    /**
     * 通过首个非空白字符进行基本格式检查。
     *
     * JSON 必须以对象或数组开始；
     * CSV 不应以 JSON 根节点字符开始。
     * 更严格的结构校验交给现有解析服务处理。
     */
    private boolean matchesContent(
            ImportFileFormat format,
            String content
    ) {
        String trimmed = content.stripLeading();

        if (trimmed.isEmpty()) {
            return false;
        }

        char first = trimmed.charAt(0);

        if (format == ImportFileFormat.JSON) {
            return first == '{' || first == '[';
        }

        return first != '{' && first != '[';
    }

    private ResponseEntity<ApiResponse<MetadataImportBatchResponse>>
    error(
            HttpStatus status,
            int code,
            String message
    ) {
        return ResponseEntity
                .status(status)
                .body(new ApiResponse<>(code, message, null));
    }

    private String formatSize(long bytes) {
        if (bytes % (1024L * 1024) == 0) {
            return (bytes / (1024L * 1024)) + " MB";
        }

        return (bytes / 1024L) + " KB";
    }
}
