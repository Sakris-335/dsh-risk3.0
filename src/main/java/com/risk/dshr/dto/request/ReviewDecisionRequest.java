package com.risk.dshr.dto.request;

import jakarta.validation.constraints.Size;

public record ReviewDecisionRequest(

        @Size(max = 2000, message = "审核意见不能超过2000个字符")
        String comment

) {
}