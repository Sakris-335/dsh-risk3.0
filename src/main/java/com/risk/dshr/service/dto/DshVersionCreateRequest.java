package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.DshVersionChannel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record DshVersionCreateRequest(

        @NotBlank(message = "DSH 版本号不能为空")
        @Size(max = 80, message = "DSH 版本号不能超过80个字符")
        String version,

        @NotNull(message = "发布渠道不能为空")
        DshVersionChannel channel,

        LocalDate releaseDate,

        @Size(max = 500, message = "来源链接不能超过500个字符")
        String sourceUrl
) {
}
