package com.risk.dshr.service.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.HashSet;
import java.util.List;

public record CombinationCheckRequest(

        @NotNull(message = "userId 不能为空")
        Long userId,

        @NotNull(message = "dshVersionId 不能为空")
        Long dshVersionId,

        @NotNull(message = "pluginVersionIds 不能为空")
        @Size(min = 1, max = 20, message = "插件版本数量必须在 1 到 20 之间")
        List<Long> pluginVersionIds

) {

    /**
     * 校验插件版本 ID 是否重复。
     *
     * 当 pluginVersionIds 为 null 时交由 @NotNull 处理，
     * 避免重复产生无意义的校验错误。
     */
    @AssertTrue(message = "pluginVersionIds 中不能包含重复的 ID")
    public boolean isPluginVersionIdsDistinct() {
        if (pluginVersionIds == null) {
            return true;
        }

        return new HashSet<>(pluginVersionIds).size()
                == pluginVersionIds.size();
    }
}