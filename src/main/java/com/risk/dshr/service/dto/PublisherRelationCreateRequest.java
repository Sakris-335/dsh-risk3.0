package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.RelationType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PublisherRelationCreateRequest(

        @NotNull(message = "插件版本 A ID 不能为空")
        @Positive(message = "插件版本 A ID 必须为正整数")
        Long pluginVersionAId,

        @NotNull(message = "插件版本 B ID 不能为空")
        @Positive(message = "插件版本 B ID 必须为正整数")
        Long pluginVersionBId,

        @NotNull(message = "关系类型不能为空")
        RelationType relationType,

        String description,

        @Size(max = 500, message = "证据地址不能超过 500 个字符")
        String evidenceUrl
) {
}