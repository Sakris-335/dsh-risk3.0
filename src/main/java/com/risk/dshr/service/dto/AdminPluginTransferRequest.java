package com.risk.dshr.service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AdminPluginTransferRequest(

        @NotNull(message = "目标发布者 ID 不能为空")
        @Positive(message = "目标发布者 ID 必须大于0")
        Long publisherId

) {
}
