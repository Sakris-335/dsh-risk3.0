package com.risk.dshr.semver.solver;

import com.risk.dshr.semver.model.VersionConstraint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 版本约束求解器。
 *
 * 将多个插件针对同一个依赖模块声明的版本约束进行求交，
 * 判断是否存在满足全部声明约束的版本。
 *
 * 当前阶段采用区间约束求交方式，不枚举具体版本，
 * 也不负责判断插件运行时兼容性。
 */
public final class ConstraintSolver {

    private ConstraintSolver() {
        // Utility class
    }

    /**
     * 求解多个依赖模块的版本约束。
     *
     * @param moduleConstraints
     *        依赖模块名称与其对应的多个版本约束。
     *        同一个模块的所有约束必须同时满足。
     * @return 求解结果
     */
    public static SolveResult solve(
            Map<String, List<VersionConstraint>> moduleConstraints) {

        Objects.requireNonNull(
                moduleConstraints,
                "moduleConstraints must not be null"
        );

        Map<String, VersionConstraint> intersections =
                new LinkedHashMap<>();

        List<String> unsatisfiableModules = new ArrayList<>();

        for (Map.Entry<String, List<VersionConstraint>> entry
                : moduleConstraints.entrySet()) {

            String moduleName = entry.getKey();
            List<VersionConstraint> constraints = entry.getValue();

            if (moduleName == null || moduleName.isBlank()) {
                throw new IllegalArgumentException(
                        "Module name must not be null or blank"
                );
            }

            if (constraints == null) {
                throw new IllegalArgumentException(
                        "Constraint list must not be null for module: "
                                + moduleName
                );
            }

            // 没有约束声明时，该模块不限制版本。
            VersionConstraint intersection;

            if (constraints.isEmpty()) {
                intersection = VersionConstraint.any();
            } else {
                for (VersionConstraint constraint : constraints) {
                    if (constraint == null) {
                        throw new IllegalArgumentException(
                                "Constraint must not be null for module: "
                                        + moduleName
                        );
                    }
                }

                intersection =
                        VersionConstraint.intersection(constraints);
            }

            intersections.put(moduleName, intersection);

            if (intersection.isEmpty()) {
                unsatisfiableModules.add(moduleName);
            }
        }

        Status status = unsatisfiableModules.isEmpty()
                ? Status.SAT
                : Status.UNSAT;

        return new SolveResult(
                status,
                intersections,
                unsatisfiableModules
        );
    }

    /**
     * 求解状态。
     */
    public enum Status {
        /**
         * 所有依赖模块的约束交集均非空。
         */
        SAT,

        /**
         * 至少一个依赖模块的约束交集为空。
         */
        UNSAT
    }

    /**
     * 求解结果。
     */
    public static final class SolveResult {

        private final Status status;

        private final Map<String, VersionConstraint> moduleIntersections;

        private final List<String> unsatisfiableModules;

        private SolveResult(
                Status status,
                Map<String, VersionConstraint> moduleIntersections,
                List<String> unsatisfiableModules) {

            this.status = Objects.requireNonNull(status);

            this.moduleIntersections = Collections.unmodifiableMap(
                    new LinkedHashMap<>(moduleIntersections)
            );

            this.unsatisfiableModules = Collections.unmodifiableList(
                    new ArrayList<>(unsatisfiableModules)
            );
        }

        /**
         * 获取求解状态。
         */
        public Status getStatus() {
            return status;
        }

        /**
         * 判断整体约束是否可满足。
         */
        public boolean isSatisfiable() {
            return status == Status.SAT;
        }

        /**
         * 获取每个依赖模块的约束交集。
         *
         * 如果某个模块的交集为空，其对应值为 VersionConstraint.none()。
         */
        public Map<String, VersionConstraint> getModuleIntersections() {
            return moduleIntersections;
        }

        /**
         * 获取约束交集为空的依赖模块名称。
         */
        public List<String> getUnsatisfiableModules() {
            return unsatisfiableModules;
        }
    }
}
