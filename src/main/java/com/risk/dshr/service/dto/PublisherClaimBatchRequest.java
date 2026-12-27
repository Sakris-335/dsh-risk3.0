package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.ClaimSupportStatus;

import java.util.List;

public record PublisherClaimBatchRequest(
        List<Long> dshVersionIds,
        ClaimSupportStatus supportStatus,
        String evidenceUrl
) {
}