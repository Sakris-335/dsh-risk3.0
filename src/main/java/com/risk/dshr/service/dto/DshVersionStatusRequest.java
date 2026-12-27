package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.DshVersionStatus;
import jakarta.validation.constraints.NotNull;

public record DshVersionStatusRequest(

        @NotNull(message = "宿主版本状态不能为空")
        DshVersionStatus status
) {
}
