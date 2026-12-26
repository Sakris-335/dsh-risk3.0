package com.risk.dshr.semver.solver;

import com.risk.dshr.semver.model.VersionConstraint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.LinkedHashMap;

/**
 * 不可满足约束核心提取器。
 *
 * 使用删除式算法提取一个包含意义上的极小不可满足子集（MUS）。
 *
 * 注意：
 * 1. 不保证提取出的 MUS 是基数最小的；
 * 2. 如果输入中存在多个独立的冲突核心，本算法返回其中一个；
 * 3. 每个约束必须保留其插件来源和依赖模块名称。
 */
public final class UnsatCoreExtractor {

    private UnsatCoreExtractor() {
        // Utility class
    }

    /**
     * 从约束集合中提取一个极小不可满足子集。
     *
     * @param entries 带插件来源和依赖模块信息的约束集合
     * @return MUS 提取结果；如果输入为空或整体可满足，则返回空核心
     */
    public static UnsatCore extract(List<ConstraintEntry> entries) {
        Objects.requireNonNull(entries, "entries must not be null");

        List<ConstraintEntry> current = new ArrayList<>();

        for (ConstraintEntry entry : entries) {
            if (entry == null) {
                throw new IllegalArgumentException(
                        "Constraint entry must not be null"
                );
            }

            current.add(entry);
        }

        if (current.isEmpty() || isSatisfiable(current)) {
            return new UnsatCore(List.of(), false);
        }

        /*
         * 删除式算法：
         * 如果删除某个约束后剩余集合仍然 UNSAT，
         * 则该约束不是当前 MUS 的必要组成部分。
         */
        int index = 0;

        while (index < current.size()) {
            List<ConstraintEntry> candidate =
                    new ArrayList<>(current);

            candidate.remove(index);

            if (!isSatisfiable(candidate)) {
                // 删除后仍然 UNSAT，永久移除该约束。
                current = candidate;
            } else {
                // 删除后变成 SAT，当前约束必须保留。
                index++;
            }
        }

        return new UnsatCore(current, true);
    }

    /**
     * 判断带来源的约束集合是否整体可满足。
     *
     * 不同依赖模块之间相互独立：
     * 同一模块的所有约束必须同时满足。
     */
    private static boolean isSatisfiable(
            List<ConstraintEntry> entries) {

        Map<String, List<VersionConstraint>> grouped =
                new LinkedHashMap<>();

        for (ConstraintEntry entry : entries) {
            grouped.computeIfAbsent(
                    entry.getModuleName(),
                    key -> new ArrayList<>()
            ).add(entry.getConstraint());
        }

        for (List<VersionConstraint> constraints : grouped.values()) {
            VersionConstraint intersection =
                    VersionConstraint.intersection(constraints);

            if (intersection.isEmpty()) {
                return false;
            }
        }

        return true;
    }

    /**
     * 带来源信息的单条约束。
     */
    public static final class ConstraintEntry {

        private final String pluginId;

        private final String moduleName;

        private final VersionConstraint constraint;

        public ConstraintEntry(
                String pluginId,
                String moduleName,
                VersionConstraint constraint) {

            if (pluginId == null || pluginId.isBlank()) {
                throw new IllegalArgumentException(
                        "Plugin ID must not be null or blank"
                );
            }

            if (moduleName == null || moduleName.isBlank()) {
                throw new IllegalArgumentException(
                        "Module name must not be null or blank"
                );
            }

            this.pluginId = pluginId;
            this.moduleName = moduleName;
            this.constraint = Objects.requireNonNull(
                    constraint,
                    "constraint must not be null"
            );
        }

        public String getPluginId() {
            return pluginId;
        }

        public String getModuleName() {
            return moduleName;
        }

        public VersionConstraint getConstraint() {
            return constraint;
        }
    }

    /**
     * MUS 提取结果。
     */
    public static final class UnsatCore {

        private final List<ConstraintEntry> entries;

        private final boolean minimal;

        private UnsatCore(
                List<ConstraintEntry> entries,
                boolean minimal) {

            this.entries = Collections.unmodifiableList(
                    new ArrayList<>(entries)
            );

            this.minimal = minimal;
        }

        /**
         * 获取 MUS 中的约束条目。
         */
        public List<ConstraintEntry> getEntries() {
            return entries;
        }

        /**
         * 获取 MUS 涉及的插件 ID。
         *
         * 使用插入顺序去重。
         */
        public Set<String> getPluginIds() {
            Set<String> pluginIds = new LinkedHashSet<>();

            for (ConstraintEntry entry : entries) {
                pluginIds.add(entry.getPluginId());
            }

            return Collections.unmodifiableSet(pluginIds);
        }

        /**
         * 获取 MUS 涉及的依赖模块名称。
         *
         * 使用插入顺序去重。
         */
        public Set<String> getModuleNames() {
            Set<String> moduleNames = new LinkedHashSet<>();

            for (ConstraintEntry entry : entries) {
                moduleNames.add(entry.getModuleName());
            }

            return Collections.unmodifiableSet(moduleNames);
        }

        /**
         * 获取 MUS 中约束条目数量。
         */
        public int size() {
            return entries.size();
        }

        /**
         * 判断是否为空核心。
         */
        public boolean isEmpty() {
            return entries.isEmpty();
        }

        /**
         * 是否为经过删除式算法验证的极小不可满足子集。
         */
        public boolean isMinimal() {
            return minimal;
        }
    }
}
