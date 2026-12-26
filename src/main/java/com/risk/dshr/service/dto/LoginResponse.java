package com.risk.dshr.service.dto;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {
}