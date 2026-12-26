package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.ClaimSourceType;
import com.risk.dshr.entity.enums.ClaimSupportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PublisherClaimCreateRequest(

        @NotNull(message = "DSH 版本 ID 不能为空")
        @Positive(message = "DSH 版本 ID 必须为正整数")
        Long dshVersionId,

        @NotNull(message = "兼容性支持状态不能为空")
        ClaimSupportStatus supportStatus,

        @NotNull(message = "声明来源类型不能为空")
        ClaimSourceType sourceType,

        @Size(max = 500, message = "证据地址不能超过 500 个字符")
        String evidenceUrl
) {
}