package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.DshVersionChannel;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record DshVersionUpdateRequest(

        @NotNull(message = "发布渠道不能为空")
        DshVersionChannel channel,

        LocalDate releaseDate,

        @Size(max = 500, message = "来源链接不能超过500个字符")
        String sourceUrl
) {
}
