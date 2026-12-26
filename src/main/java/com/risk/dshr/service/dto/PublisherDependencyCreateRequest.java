package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.DependencySourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PublisherDependencyCreateRequest(

        @NotBlank(message = "依赖模块名称不能为空")
        @Size(max = 200, message = "依赖模块名称不能超过 200 个字符")
        String dependencyName,

        @NotBlank(message = "原始版本约束不能为空")
        @Size(max = 500, message = "原始版本约束不能超过 500 个字符")
        String rawConstraint,

        @NotNull(message = "依赖来源类型不能为空")
        DependencySourceType sourceType,

        @Size(max = 500, message = "证据地址不能超过 500 个字符")
        String evidenceUrl
) {
}