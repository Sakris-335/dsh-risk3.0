package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminUserCreateRequest(

        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 50, message = "用户名长度必须在3到50之间")
        @Pattern(
                regexp = "^[A-Za-z0-9._-]+$",
                message = "用户名只能包含字母、数字、点、下划线和连字符"
        )
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 12, max = 72, message = "密码长度必须在12到72之间")
        String password,

        @Size(max = 50, message = "显示名称长度不能超过50")
        String displayName,

        @NotNull(message = "用户角色不能为空")
        UserRole role

) {
}