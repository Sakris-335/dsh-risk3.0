package com.risk.dshr.semver.solver;

import com.risk.dshr.semver.model.SemanticVersion;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.parser.ConstraintParser;
import com.risk.dshr.semver.parser.VersionParser;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConstraintSolverTest {

    private VersionConstraint parse(String expression) {
        return ConstraintParser.parse(expression);
    }

    private SemanticVersion version(String value) {
        return VersionParser.parse(value);
    }

    private Map<String, List<VersionConstraint>> input(
            String module,
            VersionConstraint... constraints) {

        Map<String, List<VersionConstraint>> map =
                new LinkedHashMap<>();

        map.put(module, List.of(constraints));

        return map;
    }

    @Test
    void shouldRejectNullInput() {
        assertThrows(
                NullPointerException.class,
                () -> ConstraintSolver.solve(null)
        );
    }

    @Test
    void shouldReturnSatForEmptyInput() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(Map.of());

        assertEquals(
                ConstraintSolver.Status.SAT,
                result.getStatus()
        );

        assertTrue(result.isSatisfiable());
        assertTrue(result.getModuleIntersections().isEmpty());
        assertTrue(result.getUnsatisfiableModules().isEmpty());
    }

    @Test
    void shouldReturnSatForSingleExactConstraint() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input("core", parse("1.2.3"))
                );

        assertTrue(result.isSatisfiable());
        assertTrue(
                result.getModuleIntersections()
                        .get("core")
                        .contains(version("1.2.3"))
        );
    }

    @Test
    void shouldReturnSatForSingleRangeConstraint() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input("core", parse(">=1.0.0 <2.0.0"))
                );

        assertTrue(result.isSatisfiable());

        VersionConstraint intersection =
                result.getModuleIntersections().get("core");

        assertTrue(intersection.contains(version("1.5.0")));
        assertFalse(intersection.contains(version("2.0.0")));
    }

    @Test
    void shouldReturnSatWhenTwoConstraintsOverlap() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse(">=1.0.0"),
                                parse("<2.0.0")
                        )
                );

        assertTrue(result.isSatisfiable());

        VersionConstraint intersection =
                result.getModuleIntersections().get("core");

        assertTrue(intersection.contains(version("1.5.0")));
        assertFalse(intersection.contains(version("2.0.0")));
    }

    @Test
    void shouldReturnUnsatWhenTwoConstraintsDoNotOverlap() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse("<2.0.0"),
                                parse(">=2.0.0")
                        )
                );

        assertFalse(result.isSatisfiable());

        assertEquals(
                ConstraintSolver.Status.UNSAT,
                result.getStatus()
        );

        assertTrue(
                result.getModuleIntersections()
                        .get("core")
                        .isEmpty()
        );

        assertEquals(
                List.of("core"),
                result.getUnsatisfiableModules()
        );
    }

    @Test
    void shouldReturnSatForIdenticalConstraints() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse(">=1.0.0 <2.0.0"),
                                parse(">=1.0.0 <2.0.0")
                        )
                );

        assertTrue(result.isSatisfiable());
    }

    @Test
    void shouldReturnSatForExactVersionInsideRange() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse("1.5.0"),
                                parse(">=1.0.0 <2.0.0")
                        )
                );

        assertTrue(result.isSatisfiable());

        assertTrue(
                result.getModuleIntersections()
                        .get("core")
                        .contains(version("1.5.0"))
        );
    }

    @Test
    void shouldReturnUnsatForExactVersionOutsideRange() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse("2.0.0"),
                                parse(">=1.0.0 <2.0.0")
                        )
                );

        assertFalse(result.isSatisfiable());
    }

    @Test
    void shouldRespectInclusiveBoundary() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse("<=2.0.0"),
                                parse(">=2.0.0")
                        )
                );

        assertTrue(result.isSatisfiable());

        assertTrue(
                result.getModuleIntersections()
                        .get("core")
                        .contains(version("2.0.0"))
        );
    }

    @Test
    void shouldRespectExclusiveBoundary() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse("<2.0.0"),
                                parse(">=2.0.0")
                        )
                );

        assertFalse(result.isSatisfiable());
    }

    @Test
    void shouldSupportAnyConstraint() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                VersionConstraint.any(),
                                parse("1.2.3")
                        )
                );

        assertTrue(result.isSatisfiable());

        assertTrue(
                result.getModuleIntersections()
                        .get("core")
                        .contains(version("1.2.3"))
        );
    }

    @Test
    void shouldTreatEmptyConstraintListAsAny() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put("core", List.of());

        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(constraints);

        assertTrue(result.isSatisfiable());

        assertTrue(
                result.getModuleIntersections()
                        .get("core")
                        .isAny()
        );
    }

    @Test
    void shouldSolveMultipleIndependentModules() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put(
                "core",
                List.of(parse(">=1.0.0"), parse("<2.0.0"))
        );

        constraints.put(
                "ui",
                List.of(parse("^3.0.0"), parse("~3.2.0"))
        );

        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(constraints);

        assertTrue(result.isSatisfiable());
        assertEquals(2, result.getModuleIntersections().size());
        assertTrue(result.getUnsatisfiableModules().isEmpty());
    }

    @Test
    void shouldReturnUnsatWhenOneOfMultipleModulesConflicts() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put(
                "core",
                List.of(parse(">=1.0.0"), parse("<2.0.0"))
        );

        constraints.put(
                "ui",
                List.of(parse("<2.0.0"), parse(">=3.0.0"))
        );

        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(constraints);

        assertFalse(result.isSatisfiable());

        assertEquals(
                List.of("ui"),
                result.getUnsatisfiableModules()
        );
    }

    @Test
    void shouldReturnAllUnsatisfiableModules() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put(
                "core",
                List.of(parse("<2.0.0"), parse(">=2.0.0"))
        );

        constraints.put(
                "ui",
                List.of(parse("<1.0.0"), parse(">=3.0.0"))
        );

        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(constraints);

        assertFalse(result.isSatisfiable());

        assertEquals(
                List.of("core", "ui"),
                result.getUnsatisfiableModules()
        );
    }

    @Test
    void shouldSupportOrBranchesInConstraint() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse("1.0.0 || 3.0.0"),
                                parse(">=2.0.0")
                        )
                );

        assertTrue(result.isSatisfiable());

        VersionConstraint intersection =
                result.getModuleIntersections().get("core");

        assertTrue(intersection.contains(version("3.0.0")));
        assertFalse(intersection.contains(version("1.0.0")));
    }

    @Test
    void shouldReturnUnsatWhenOrBranchesCannotMatchOtherConstraint() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input(
                                "core",
                                parse("1.0.0 || 2.0.0"),
                                parse(">=3.0.0")
                        )
                );

        assertFalse(result.isSatisfiable());
    }

    @Test
    void shouldRejectBlankModuleName() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put(" ", List.of(parse("*")));

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintSolver.solve(constraints)
        );
    }

    @Test
    void shouldRejectNullConstraintList() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put("core", null);

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintSolver.solve(constraints)
        );
    }

    @Test
    void shouldRejectNullConstraintInsideList() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        constraints.put(
                "core",
                java.util.Arrays.asList(
                        parse(">=1.0.0"),
                        null
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ConstraintSolver.solve(constraints)
        );
    }

    @Test
    void shouldReturnUnmodifiableResultCollections() {
        ConstraintSolver.SolveResult result =
                ConstraintSolver.solve(
                        input("core", parse(">=1.0.0"))
                );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getModuleIntersections()
                        .put("another", VersionConstraint.any())
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getUnsatisfiableModules().add("another")
        );
    }

    @Test
    void shouldNotChangeInputMap() {
        Map<String, List<VersionConstraint>> constraints =
                new LinkedHashMap<>();

        List<VersionConstraint> coreConstraints =
                List.of(parse(">=1.0.0"), parse("<2.0.0"));

        constraints.put("core", coreConstraints);

        ConstraintSolver.solve(constraints);

        assertEquals(1, constraints.size());
        assertSame(coreConstraints, constraints.get("core"));
        assertEquals(2, constraints.get("core").size());
    }
}
