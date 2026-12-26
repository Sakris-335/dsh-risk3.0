package com.risk.dshr.semver.solver;

import com.risk.dshr.semver.model.VersionConstraint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 插件版本约束倒排索引。
 *
 * 以依赖模块名称为索引键，保存对应的插件约束条目。
 *
 * 主要功能：
 * 1. 按依赖模块查询约束；
 * 2. 按插件 ID 筛选约束；
 * 3. 将选中插件的约束按模块分组；
 * 4. 调用 ConstraintSolver 执行组合约束求解；
 * 5. 调用 UnsatCoreExtractor 提取不可满足核心。
 *
 * 本类不负责数据库访问，也不负责插件元数据解析。
 */
public final class PluginConstraintIndex {

    /**
     * 原始约束条目，保持输入顺序。
     */
    private final List<UnsatCoreExtractor.ConstraintEntry> entries;

    /**
     * 依赖模块倒排索引。
     *
     * key：依赖模块名称
     * value：声明该模块约束的插件条目
     */
    private final Map<String, List<UnsatCoreExtractor.ConstraintEntry>>
            moduleIndex;

    /**
     * 插件倒排索引。
     *
     * key：插件 ID
     * value：该插件声明的约束条目
     */
    private final Map<String, List<UnsatCoreExtractor.ConstraintEntry>>
            pluginIndex;

    /**
     * 根据约束条目构建索引。
     *
     * @param entries 插件约束条目集合
     */
    public PluginConstraintIndex(
            List<UnsatCoreExtractor.ConstraintEntry> entries) {

        Objects.requireNonNull(entries, "entries must not be null");

        List<UnsatCoreExtractor.ConstraintEntry> entryCopy =
                new ArrayList<>();

        Map<String, List<UnsatCoreExtractor.ConstraintEntry>> modules =
                new LinkedHashMap<>();

        Map<String, List<UnsatCoreExtractor.ConstraintEntry>> plugins =
                new LinkedHashMap<>();

        for (UnsatCoreExtractor.ConstraintEntry entry : entries) {
            if (entry == null) {
                throw new IllegalArgumentException(
                        "Constraint entry must not be null"
                );
            }

            entryCopy.add(entry);

            modules.computeIfAbsent(
                    entry.getModuleName(),
                    key -> new ArrayList<>()
            ).add(entry);

            plugins.computeIfAbsent(
                    entry.getPluginId(),
                    key -> new ArrayList<>()
            ).add(entry);
        }

        this.entries = Collections.unmodifiableList(entryCopy);
        this.moduleIndex = immutableIndex(modules);
        this.pluginIndex = immutableIndex(plugins);
    }

    /**
     * 将索引内部的列表和 Map 转为不可修改集合。
     */
    private static Map<String, List<UnsatCoreExtractor.ConstraintEntry>>
    immutableIndex(
            Map<String, List<UnsatCoreExtractor.ConstraintEntry>> source) {

        Map<String, List<UnsatCoreExtractor.ConstraintEntry>> result =
                new LinkedHashMap<>();

        for (Map.Entry<String,
                List<UnsatCoreExtractor.ConstraintEntry>> entry
                : source.entrySet()) {

            result.put(
                    entry.getKey(),
                    Collections.unmodifiableList(
                            new ArrayList<>(entry.getValue())
                    )
            );
        }

        return Collections.unmodifiableMap(result);
    }

    /**
     * 获取索引中的全部约束条目。
     */
    public List<UnsatCoreExtractor.ConstraintEntry> getEntries() {
        return entries;
    }

    /**
     * 获取索引中涉及的全部依赖模块名称。
     */
    public Set<String> getModuleNames() {
        return Collections.unmodifiableSet(
                new LinkedHashSet<>(moduleIndex.keySet())
        );
    }

    /**
     * 获取索引中涉及的全部插件 ID。
     */
    public Set<String> getPluginIds() {
        return Collections.unmodifiableSet(
                new LinkedHashSet<>(pluginIndex.keySet())
        );
    }

    /**
     * 根据依赖模块名称查询约束条目。
     *
     * @param moduleName 依赖模块名称
     * @return 对应约束条目；不存在时返回空列表
     */
    public List<UnsatCoreExtractor.ConstraintEntry> findByModule(
            String moduleName) {

        if (moduleName == null || moduleName.isBlank()) {
            throw new IllegalArgumentException(
                    "Module name must not be null or blank"
            );
        }

        return moduleIndex.getOrDefault(moduleName, List.of());
    }

    /**
     * 根据插件 ID 查询该插件的全部约束条目。
     *
     * @param pluginId 插件 ID
     * @return 对应约束条目；不存在时返回空列表
     */
    public List<UnsatCoreExtractor.ConstraintEntry> findByPlugin(
            String pluginId) {

        if (pluginId == null || pluginId.isBlank()) {
            throw new IllegalArgumentException(
                    "Plugin ID must not be null or blank"
            );
        }

        return pluginIndex.getOrDefault(pluginId, List.of());
    }

    /**
     * 根据选中的插件 ID 筛选约束条目。
     *
     * 保持原始输入顺序，不改变约束本身。
     *
     * @param selectedPluginIds 用户选中的插件 ID 集合
     * @return 被选中插件对应的约束条目
     */
    public List<UnsatCoreExtractor.ConstraintEntry> findByPlugins(
            Set<String> selectedPluginIds) {

        Objects.requireNonNull(
                selectedPluginIds,
                "selectedPluginIds must not be null"
        );

        validatePluginIds(selectedPluginIds);

        List<UnsatCoreExtractor.ConstraintEntry> result =
                new ArrayList<>();

        for (UnsatCoreExtractor.ConstraintEntry entry : entries) {
            if (selectedPluginIds.contains(entry.getPluginId())) {
                result.add(entry);
            }
        }

        return Collections.unmodifiableList(result);
    }

    /**
     * 将选中插件的约束按依赖模块分组。
     *
     * @param selectedPluginIds 选中的插件 ID
     * @return 模块名称到约束集合的映射
     */
    public Map<String, List<VersionConstraint>> groupByModule(
            Set<String> selectedPluginIds) {

        List<UnsatCoreExtractor.ConstraintEntry> selectedEntries =
                findByPlugins(selectedPluginIds);

        Map<String, List<VersionConstraint>> grouped =
                new LinkedHashMap<>();

        for (UnsatCoreExtractor.ConstraintEntry entry : selectedEntries) {
            grouped.computeIfAbsent(
                    entry.getModuleName(),
                    key -> new ArrayList<>()
            ).add(entry.getConstraint());
        }

        Map<String, List<VersionConstraint>> result =
                new LinkedHashMap<>();

        for (Map.Entry<String, List<VersionConstraint>> entry
                : grouped.entrySet()) {

            result.put(
                    entry.getKey(),
                    Collections.unmodifiableList(
                            new ArrayList<>(entry.getValue())
                    )
            );
        }

        return Collections.unmodifiableMap(result);
    }

    /**
     * 对选中插件的约束执行 SAT/UNSAT 求解。
     *
     * @param selectedPluginIds 用户选中的插件 ID
     * @return 求解结果
     */
    public ConstraintSolver.SolveResult solve(
            Set<String> selectedPluginIds) {

        Map<String, List<VersionConstraint>> grouped =
                groupByModule(selectedPluginIds);

        return ConstraintSolver.solve(grouped);
    }

    /**
     * 对选中插件的约束提取一个 MUS。
     *
     * 如果约束整体可满足，返回空核心。
     *
     * @param selectedPluginIds 用户选中的插件 ID
     * @return MUS 提取结果
     */
    public UnsatCoreExtractor.UnsatCore extractUnsatCore(
            Set<String> selectedPluginIds) {

        List<UnsatCoreExtractor.ConstraintEntry> selectedEntries =
                findByPlugins(selectedPluginIds);

        return UnsatCoreExtractor.extract(selectedEntries);
    }

    /**
     * 校验插件 ID 集合。
     */
    private static void validatePluginIds(Set<String> pluginIds) {
        for (String pluginId : pluginIds) {
            if (pluginId == null || pluginId.isBlank()) {
                throw new IllegalArgumentException(
                        "Selected plugin ID must not be null or blank"
                );
            }
        }
    }
}
