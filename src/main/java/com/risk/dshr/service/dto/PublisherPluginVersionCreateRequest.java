package com.risk.dshr.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record PublisherPluginVersionCreateRequest(

        @NotBlank(message = "插件版本号不能为空")
        @Size(max = 80, message = "插件版本号不能超过 80 个字符")
        String version,

        @Size(max = 80, message = "包版本号不能超过 80 个字符")
        String packageVersion,

        String releaseNotes,

        LocalDate releaseDate,

        @Size(max = 500, message = "来源地址不能超过 500 个字符")
        String sourceUrl
) {
}