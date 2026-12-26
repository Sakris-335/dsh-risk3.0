package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.ImportFileFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MetadataImportRequest(

        @NotBlank(message = "导入文件名不能为空")
        @Size(max = 255, message = "导入文件名不能超过255个字符")
        String fileName,

        @NotNull(message = "导入文件格式不能为空")
        ImportFileFormat fileFormat,

        @NotBlank(message = "导入文件内容不能为空")
        String content
) {
}
