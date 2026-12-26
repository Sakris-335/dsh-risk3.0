package com.risk.dshr.semver.solver;

import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.parser.ConstraintParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UnsatCoreExtractorTest {

    private VersionConstraint parse(String expression) {
        return ConstraintParser.parse(expression);
    }

    private UnsatCoreExtractor.ConstraintEntry entry(
            String pluginId,
            String moduleName,
            String expression) {

        return new UnsatCoreExtractor.ConstraintEntry(
                pluginId,
                moduleName,
                parse(expression)
        );
    }

    /**
     * 使用 ConstraintSolver 验证一组带来源约束是否可满足。
     */
    private boolean isSatisfiable(
            List<UnsatCoreExtractor.ConstraintEntry> entries) {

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
    void shouldRejectNullInput() {
        assertThrows(
                NullPointerException.class,
                () -> UnsatCoreExtractor.extract(null)
        );
    }

    @Test
    void shouldRejectNullEntry() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                new ArrayList<>();

        entries.add(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> UnsatCoreExtractor.extract(entries)
        );
    }

    @Test
    void shouldReturnEmptyCoreForEmptyInput() {
        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(List.of());

        assertTrue(result.isEmpty());
        assertEquals(0, result.size());
        assertFalse(result.isMinimal());
    }

    @Test
    void shouldReturnEmptyCoreForSatisfiableInput() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", ">=1.0.0"),
                        entry("plugin-b", "core", "<2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isEmpty());
        assertFalse(result.isMinimal());
    }

    @Test
    void shouldExtractCoreFromTwoConflictingConstraints() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertFalse(result.isEmpty());
        assertTrue(result.isMinimal());
        assertEquals(2, result.size());
    }

    @Test
    void shouldIdentifyPluginsInUnsatCore() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertEquals(
                Set.of("plugin-a", "plugin-b"),
                result.getPluginIds()
        );
    }

    @Test
    void shouldIdentifyModulesInUnsatCore() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertEquals(
                Set.of("core"),
                result.getModuleNames()
        );
    }

    @Test
    void shouldRemoveIrrelevantSatisfiableConstraint() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0"),
                        entry("plugin-c", "core", ">=1.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertEquals(2, result.size());

        assertFalse(
                result.getPluginIds().contains("plugin-c")
        );
    }

    @Test
    void shouldExtractCoreFromThreeConstraints() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", ">=1.0.0"),
                        entry("plugin-b", "core", "<2.0.0"),
                        entry("plugin-c", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertEquals(2, result.size());
    }

    @Test
    void shouldPreserveOriginalConstraintEntries() {
        UnsatCoreExtractor.ConstraintEntry first =
                entry("plugin-a", "core", "<2.0.0");

        UnsatCoreExtractor.ConstraintEntry second =
                entry("plugin-b", "core", ">=2.0.0");

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(List.of(first, second));

        assertTrue(result.getEntries().contains(first));
        assertTrue(result.getEntries().contains(second));
    }

    @Test
    void shouldExtractCoreOnlyFromConflictingModule() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0"),
                        entry("plugin-c", "ui", ">=1.0.0"),
                        entry("plugin-d", "ui", "<3.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertEquals(Set.of("core"), result.getModuleNames());
        assertEquals(2, result.size());
    }

    @Test
    void shouldExtractCoreWhenMultipleModulesAreUnsatisfiable() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0"),
                        entry("plugin-c", "ui", "<1.0.0"),
                        entry("plugin-d", "ui", ">=3.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertFalse(result.isEmpty());

        // 算法返回一个 MUS，不要求同时返回所有独立冲突核心。
        assertTrue(
                result.getModuleNames().contains("core")
                        || result.getModuleNames().contains("ui")
        );
    }

    @Test
    void shouldPreserveOrBranchSemantics() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "1.0.0 || 2.0.0"),
                        entry("plugin-b", "core", ">=3.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertEquals(2, result.size());
    }

    @Test
    void shouldDetectExactVersionConflict() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "1.0.0"),
                        entry("plugin-b", "core", "2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertEquals(2, result.size());
    }

    @Test
    void shouldDetectBoundaryConflict() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertEquals(2, result.size());
    }

    @Test
    void shouldPreserveInputList() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                new ArrayList<>(List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0"),
                        entry("plugin-c", "core", ">=1.0.0")
                ));

        List<UnsatCoreExtractor.ConstraintEntry> original =
                new ArrayList<>(entries);

        UnsatCoreExtractor.extract(entries);

        assertEquals(original, entries);
    }

    @Test
    void shouldReturnUnmodifiableCoreEntries() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getEntries().clear()
        );
    }

    @Test
    void shouldReturnUnmodifiablePluginIds() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getPluginIds().add("plugin-c")
        );
    }

    @Test
    void shouldReturnUnmodifiableModuleNames() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getModuleNames().add("ui")
        );
    }

    @Test
    void shouldVerifyMinimalityByRemovingEachCoreEntry() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0"),
                        entry("plugin-c", "core", ">=1.0.0"),
                        entry("plugin-d", "ui", ">=1.0.0")
                );

        UnsatCoreExtractor.UnsatCore result =
                UnsatCoreExtractor.extract(entries);

        assertTrue(result.isMinimal());
        assertFalse(result.isEmpty());
        assertFalse(isSatisfiable(result.getEntries()));

        for (int i = 0; i < result.size(); i++) {
            List<UnsatCoreExtractor.ConstraintEntry> reduced =
                    new ArrayList<>(result.getEntries());

            reduced.remove(i);

            assertTrue(
                    isSatisfiable(reduced),
                    "Removing core entry at index " + i
                            + " should make the remaining set SAT"
            );
        }
    }

    @Test
    void shouldRejectBlankPluginId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new UnsatCoreExtractor.ConstraintEntry(
                        " ",
                        "core",
                        parse("*")
                )
        );
    }

    @Test
    void shouldRejectBlankModuleName() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new UnsatCoreExtractor.ConstraintEntry(
                        "plugin-a",
                        " ",
                        parse("*")
                )
        );
    }

    @Test
    void shouldRejectNullConstraint() {
        assertThrows(
                NullPointerException.class,
                () -> new UnsatCoreExtractor.ConstraintEntry(
                        "plugin-a",
                        "core",
                        null
                )
        );
    }
}
