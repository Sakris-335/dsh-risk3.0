package com.risk.dshr.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminUserResetPasswordRequest(

        @NotBlank(message = "新密码不能为空")
        @Size(min = 12, max = 72, message = "密码长度必须在12到72之间")
        String newPassword

) {
}