package com.risk.dshr.service.dto;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;

import java.time.LocalDateTime;

public record AdminUserResponse(

        Long id,

        String username,

        String displayName,

        UserRole role,

        UserStatus status,

        LocalDateTime createdAt,

        LocalDateTime updatedAt

) {

    public static AdminUserResponse from(SysUser user) {
        return new AdminUserResponse(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}