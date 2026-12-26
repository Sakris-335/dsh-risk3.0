package com.risk.dshr.semver.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 插件组合兼容性检测请求。
 */
public final class CompatibilityCheckRequest {

    private final PluginSelection pluginSelection;
    private final List<String> unknownReasons;

    public CompatibilityCheckRequest(
            PluginSelection pluginSelection,
            List<String> unknownReasons
    ) {
        if (pluginSelection == null) {
            throw new IllegalArgumentException(
                    "Plugin selection must not be null."
            );
        }

        if (unknownReasons == null) {
            throw new IllegalArgumentException(
                    "Unknown reasons must not be null."
            );
        }

        List<String> copiedReasons = new ArrayList<>();

        for (String reason : unknownReasons) {
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException(
                        "Unknown reason must not be null or blank."
                );
            }

            copiedReasons.add(reason);
        }

        this.pluginSelection = pluginSelection;
        this.unknownReasons = Collections.unmodifiableList(copiedReasons);
    }

    /**
     * 仅提供插件集合的简化构造方式。
     */
    public CompatibilityCheckRequest(PluginSelection pluginSelection) {
        this(pluginSelection, Collections.emptyList());
    }

    public PluginSelection getPluginSelection() {
        return pluginSelection;
    }

    public List<String> getUnknownReasons() {
        return unknownReasons;
    }

    public boolean hasUnknownReasons() {
        return !unknownReasons.isEmpty();
    }
}