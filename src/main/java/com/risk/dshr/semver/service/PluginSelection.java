package com.risk.dshr.semver.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户选择的插件集合。
 *
 * 当前组合检测最多允许选择 20 个插件，
 * 以控制两两关系检查和约束求解的规模。
 */
public final class PluginSelection {

    public static final int MAX_PLUGIN_COUNT = 20;

    private final List<String> pluginIds;
    private final Set<String> pluginIdSet;

    public PluginSelection(List<String> pluginIds) {
        if (pluginIds == null) {
            throw new IllegalArgumentException("Plugin IDs must not be null.");
        }

        if (pluginIds.size() > MAX_PLUGIN_COUNT) {
            throw new IllegalArgumentException(
                    "At most " + MAX_PLUGIN_COUNT + " plugins can be selected."
            );
        }

        LinkedHashSet<String> uniqueIds = new LinkedHashSet<>();

        for (String pluginId : pluginIds) {
            if (pluginId == null || pluginId.isBlank()) {
                throw new IllegalArgumentException(
                        "Plugin ID must not be null or blank."
                );
            }

            if (!uniqueIds.add(pluginId)) {
                throw new IllegalArgumentException(
                        "Duplicate plugin ID: " + pluginId
                );
            }
        }

        this.pluginIds = Collections.unmodifiableList(
                new ArrayList<>(uniqueIds)
        );

        this.pluginIdSet = Collections.unmodifiableSet(
                new LinkedHashSet<>(uniqueIds)
        );
    }

    public static PluginSelection of(String... pluginIds) {
        if (pluginIds == null) {
            throw new IllegalArgumentException("Plugin IDs must not be null.");
        }

        return new PluginSelection(List.of(pluginIds));
    }

    /**
     * 返回按用户选择顺序排列的插件 ID。
     */
    public List<String> getPluginIds() {
        return pluginIds;
    }

    /**
     * 返回用于索引筛选和求解的插件 ID 集合。
     */
    public Set<String> getPluginIdSet() {
        return pluginIdSet;
    }

    public int size() {
        return pluginIds.size();
    }

    public boolean isEmpty() {
        return pluginIds.isEmpty();
    }

    public boolean contains(String pluginId) {
        return pluginIdSet.contains(pluginId);
    }

    @Override
    public String toString() {
        return "PluginSelection{" +
                "pluginIds=" + pluginIds +
                '}';
    }
}