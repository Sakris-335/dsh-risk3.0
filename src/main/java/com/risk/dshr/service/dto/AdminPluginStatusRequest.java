package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.PluginStatus;
import jakarta.validation.constraints.NotNull;

public record AdminPluginStatusRequest(
        @NotNull(message = "插件目标状态不能为空")
        PluginStatus status
) {
}
