package com.risk.dshr.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修正审核材料不足的插件资料。
 */
public record PublisherPluginUpdateRequest(

        @NotBlank(message = "插件名称不能为空")
        @Size(max = 150, message = "插件名称不能超过150个字符")
        String name,

        @Size(max = 100, message = "作者前缀不能超过100个字符")
        String authorPrefix,

        @Size(max = 200, message = "包名不能超过200个字符")
        String packageName,

        @NotBlank(message = "仓库地址不能为空")
        @Size(max = 500, message = "仓库地址不能超过500个字符")
        String repoUrl,

        @NotBlank(message = "规范化仓库地址不能为空")
        @Size(max = 500, message = "规范化仓库地址不能超过500个字符")
        String repoUrlNorm,

        @Size(max = 500, message = "插件摘要不能超过500个字符")
        String summary,

        String description
) {
}