package com.risk.dshr.service.dto;

import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.enums.DshVersionChannel;
import com.risk.dshr.entity.enums.DshVersionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record DshVersionResponse(

        Long id,

        String version,

        DshVersionChannel channel,

        LocalDate releaseDate,

        String sourceUrl,

        DshVersionStatus status,

        LocalDateTime createdAt
) {

    public static DshVersionResponse from(DshVersion entity) {
        return new DshVersionResponse(
                entity.getId(),
                entity.getVersion(),
                entity.getChannel(),
                entity.getReleaseDate(),
                entity.getSourceUrl(),
                entity.getStatus(),
                entity.getCreatedAt()
        );
    }
}
