package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.HostVersionConfirmationDecision;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HostVersionConfirmationResponseRequest(

        @NotNull(message = "响应结论不能为空")
        HostVersionConfirmationDecision decision,

        @Size(max = 1000, message = "响应说明不能超过1000个字符")
        String responseNote,

        @Size(max = 500, message = "证据地址不能超过500个字符")
        String evidenceUrl
) {
}