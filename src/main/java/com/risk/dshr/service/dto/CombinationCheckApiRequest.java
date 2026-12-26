package com.risk.dshr.service.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.HashSet;
import java.util.List;

public record CombinationCheckApiRequest(

        @NotNull(message = "dshVersionId 不能为空")
        Long dshVersionId,

        @NotNull(message = "pluginVersionIds 不能为空")
        @Size(
                min = 1,
                max = 20,
                message = "插件版本数量必须在 1 到 20 之间"
        )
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