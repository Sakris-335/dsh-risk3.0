package com.risk.dshr.semver.solver;

import com.risk.dshr.semver.model.SemanticVersion;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.parser.ConstraintParser;
import com.risk.dshr.semver.service.CompatibilityCheckRequest;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import com.risk.dshr.semver.service.CompatibilityCheckService;
import com.risk.dshr.semver.service.PluginSelection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DisjunctiveConstraintRegressionTest {

    private VersionConstraint parse(String expression) {
        return ConstraintParser.parse(expression);
    }

    private UnsatCoreExtractor.ConstraintEntry entry(
            String pluginId,
            String moduleName,
            String expression
    ) {
        return new UnsatCoreExtractor.ConstraintEntry(
                pluginId,
                moduleName,
                parse(expression)
        );
    }

    private ConstraintSolver.SolveResult solve(
            String moduleName,
            String... expressions
    ) {
        List<VersionConstraint> constraints =
                new ArrayList<>();

        for (String expression : expressions) {
            constraints.add(parse(expression));
        }

        return ConstraintSolver.solve(
                Map.of(moduleName, constraints)
        );
    }

    /**
     * 使用求解器验证带来源约束集合是否整体可满足。
     */
    private boolean isSatisfiable(
            List<UnsatCoreExtractor.ConstraintEntry> entries
    ) {
        Map<String, List<VersionConstraint>> grouped =
                new LinkedHashMap<>();

        for (UnsatCoreExtractor.ConstraintEntry entry : entries) {
            grouped.computeIfAbsent(
                    entry.getModuleName(),
                    key -> new ArrayList<>()
            ).add(entry.getConstraint());
        }

        return ConstraintSolver.solve(grouped).isSatisfiable();
    }

    @Test
    @DisplayName("析取约束任意两两 SAT 但三者整体 UNSAT")
    void shouldDetectPairwiseSatButGloballyUnsatDisjunctions() {
        String a = "1.0.0 || 3.0.0";
        String b = "1.0.0 || 2.0.0";
        String c = "2.0.0 || 3.0.0";

        // A ∩ B = {1.0.0}
        assertTrue(solve("shared", a, b).isSatisfiable());

        // A ∩ C = {3.0.0}
        assertTrue(solve("shared", a, c).isSatisfiable());

        // B ∩ C = {2.0.0}
        assertTrue(solve("shared", b, c).isSatisfiable());

        // A ∩ B ∩ C = ∅
        ConstraintSolver.SolveResult result =
                solve("shared", a, b, c);

        assertFalse(result.isSatisfiable());
        assertEquals(
                ConstraintSolver.Status.UNSAT,
                result.getStatus()
        );
        assertEquals(
                List.of("shared"),
                result.getUnsatisfiableModules()
        );
        assertTrue(
                result.getModuleIntersections()
                        .get("shared")
                        .isEmpty()
        );
    }

    @Test
    @DisplayName("组合检查服务应返回三约束析取冲突及对应插件")
    void shouldReportDisjunctiveConflictThroughCompatibilityService() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(List.of(
                        entry(
                                "plugin-a",
                                "shared",
                                "1.0.0 || 3.0.0"
                        ),
                        entry(
                                "plugin-b",
                                "shared",
                                "1.0.0 || 2.0.0"
                        ),
                        entry(
                                "plugin-c",
                                "shared",
                                "2.0.0 || 3.0.0"
                        )
                ));

        CompatibilityCheckService service =
                new CompatibilityCheckService(index);

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of(
                                "plugin-a",
                                "plugin-b",
                                "plugin-c"
                        )
                )
        );

        assertEquals(
                CompatibilityCheckResult.Status.UNSAT,
                result.getStatus()
        );
        assertTrue(result.isUnsatisfiable());
        assertFalse(result.isUnknown());

        assertEquals(3, result.getUnsatCoreEntries().size());
        assertEquals(
                Set.of("plugin-a", "plugin-b", "plugin-c"),
                Set.copyOf(result.getUnsatPluginIds())
        );
        assertEquals(
                List.of("shared"),
                result.getUnsatModuleNames()
        );
        assertTrue(result.getUnknownReasons().isEmpty());
    }

    @Test
    @DisplayName("MUS 应保留三个必要约束并移除无关约束")
    void shouldExtractMinimalThreeEntryCoreAndRemoveIrrelevantEntries() {
        List<UnsatCoreExtractor.ConstraintEntry> input =
                List.of(
                        entry(
                                "plugin-a",
                                "shared",
                                "1.0.0 || 3.0.0"
                        ),
                        entry(
                                "plugin-b",
                                "shared",
                                "1.0.0 || 2.0.0"
                        ),
                        entry(
                                "plugin-c",
                                "shared",
                                "2.0.0 || 3.0.0"
                        ),
                        entry(
                                "plugin-neutral",
                                "shared",
                                "*"
                        ),
                        entry(
                                "plugin-other",
                                "another-module",
                                ">=1.0.0 <2.0.0"
                        )
                );

        UnsatCoreExtractor.UnsatCore core =
                UnsatCoreExtractor.extract(input);

        assertTrue(core.isMinimal());
        assertEquals(3, core.size());
        assertEquals(
                Set.of("plugin-a", "plugin-b", "plugin-c"),
                core.getPluginIds()
        );
        assertEquals(
                Set.of("shared"),
                core.getModuleNames()
        );

        assertFalse(isSatisfiable(core.getEntries()));

        // MUS 的极小性：移除其中任意一个约束后都应变为 SAT。
        for (int i = 0; i < core.size(); i++) {
            List<UnsatCoreExtractor.ConstraintEntry> reduced =
                    new ArrayList<>(core.getEntries());

            reduced.remove(i);

            assertTrue(
                    isSatisfiable(reduced),
                    "移除 MUS 第 " + i + " 个约束后应恢复 SAT"
            );
        }

        assertFalse(core.getPluginIds().contains("plugin-neutral"));
        assertFalse(core.getPluginIds().contains("plugin-other"));
    }

    @Test
    @DisplayName("不同依赖模块独立求解且只标记冲突模块")
    void shouldSolveModulesIndependentlyAndReportOnlyConflictingModule() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put(
                "shared",
                List.of(
                        parse("1.0.0 || 3.0.0"),
                        parse("1.0.0 || 2.0.0"),
                        parse("2.0.0 || 3.0.0")
                )
        );

        constraints.put(
                "ui",
                List.of(
                        parse(">=1.0.0 <2.0.0"),
                        parse("1.5.0")
                )
        );

        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(constraints);

        assertEquals(
                ConstraintSolver.Status.UNSAT,
                result.getStatus()
        );
        assertEquals(
                List.of("shared"),
                result.getUnsatisfiableModules()
        );

        assertTrue(
                result.getModuleIntersections()
                        .get("shared")
                        .isEmpty()
        );
        assertTrue(
                result.getModuleIntersections()
                        .get("ui")
                        .contains(new SemanticVersion(1, 5, 0))
        );
    }

    @Test
    @DisplayName("析取分支的开区间端点不得被错误纳入交集")
    void shouldRespectExclusiveEndpointsAcrossOrBranches() {
        String disjunction =
                ">=1.0.0 <2.0.0 || >=3.0.0 <4.0.0";

        // 第二个分支内部存在有效交集。
        assertTrue(
                solve("shared", disjunction, "3.5.0")
                        .isSatisfiable()
        );

        // 2.0.0 和 4.0.0 均是开区间端点，不得被纳入。
        assertFalse(
                solve(
                        "shared",
                        disjunction,
                        "2.0.0 || 4.0.0"
                ).isSatisfiable()
        );
    }
}
