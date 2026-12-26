package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.UserStatus;
import jakarta.validation.constraints.NotNull;

public record AdminUserStatusRequest(

        @NotNull(message = "账号状态不能为空")
        UserStatus status

) {
}