package com.risk.dshr.service.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.HashSet;
import java.util.List;

/**
 * 组合检查服务内部请求。
 *
 * userId：
 * - 登录用户保存历史时必须有值；
 * - 访客只计算、不保存时必须为 null。
 */
public record CombinationCheckRequest(

        Long userId,

        @NotNull(message = "dshVersionId 不能为空")
        Long dshVersionId,

        @NotNull(message = "pluginVersionIds 不能为空")
        @Size(min = 1, max = 20, message = "插件版本数量必须在 1 到 20 之间")
        List<Long> pluginVersionIds

) {

    @AssertTrue(message = "pluginVersionIds 中不能包含重复的 ID")
    public boolean isPluginVersionIdsDistinct() {
        if (pluginVersionIds == null) {
            return true;
        }

        return new HashSet<>(pluginVersionIds).size()
                == pluginVersionIds.size();
    }
}