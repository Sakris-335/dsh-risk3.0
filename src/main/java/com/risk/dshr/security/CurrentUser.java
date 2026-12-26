package com.risk.dshr.security;

import com.risk.dshr.entity.enums.UserRole;

public record CurrentUser(
        Long userId,
        String username,
        UserRole role
) {
}