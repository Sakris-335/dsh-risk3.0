package com.risk.dshr.semver.solver;

import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.parser.ConstraintParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PluginConstraintIndexTest {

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

    private List<UnsatCoreExtractor.ConstraintEntry> sampleEntries() {
        return List.of(
                entry("plugin-a", "core", ">=1.0.0"),
                entry("plugin-b", "core", "<2.0.0"),
                entry("plugin-c", "ui", "^3.0.0"),
                entry("plugin-a", "network", "~1.2.0")
        );
    }

    @Test
    void shouldRejectNullEntries() {
        assertThrows(
                NullPointerException.class,
                () -> new PluginConstraintIndex(null)
        );
    }

    @Test
    void shouldRejectNullEntryInsideList() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                new ArrayList<>();

        entries.add(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> new PluginConstraintIndex(entries)
        );
    }

    @Test
    void shouldBuildEmptyIndex() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(List.of());

        assertTrue(index.getEntries().isEmpty());
        assertTrue(index.getPluginIds().isEmpty());
        assertTrue(index.getModuleNames().isEmpty());
    }

    @Test
    void shouldBuildIndexWithAllEntries() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertEquals(4, index.getEntries().size());
    }

    @Test
    void shouldGetAllPluginIds() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertEquals(
                Set.of("plugin-a", "plugin-b", "plugin-c"),
                index.getPluginIds()
        );
    }

    @Test
    void shouldGetAllModuleNames() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertEquals(
                Set.of("core", "ui", "network"),
                index.getModuleNames()
        );
    }

    @Test
    void shouldFindEntriesByModule() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        List<UnsatCoreExtractor.ConstraintEntry> result =
                index.findByModule("core");

        assertEquals(2, result.size());

        assertTrue(
                result.stream().allMatch(
                        item -> item.getModuleName().equals("core")
                )
        );
    }

    @Test
    void shouldReturnEmptyListForUnknownModule() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertTrue(index.findByModule("unknown").isEmpty());
    }

    @Test
    void shouldFindEntriesByPlugin() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        List<UnsatCoreExtractor.ConstraintEntry> result =
                index.findByPlugin("plugin-a");

        assertEquals(2, result.size());

        assertTrue(
                result.stream().allMatch(
                        item -> item.getPluginId().equals("plugin-a")
                )
        );
    }

    @Test
    void shouldReturnEmptyListForUnknownPlugin() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertTrue(index.findByPlugin("unknown").isEmpty());
    }

    @Test
    void shouldFilterEntriesBySelectedPlugins() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        List<UnsatCoreExtractor.ConstraintEntry> result =
                index.findByPlugins(
                        Set.of("plugin-a", "plugin-c")
                );

        assertEquals(3, result.size());

        assertTrue(
                result.stream().allMatch(
                        item -> Set.of("plugin-a", "plugin-c")
                                .contains(item.getPluginId())
                )
        );
    }

    @Test
    void shouldPreserveOriginalEntryOrderWhenFiltering() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                sampleEntries();

        PluginConstraintIndex index =
                new PluginConstraintIndex(entries);

        List<UnsatCoreExtractor.ConstraintEntry> result =
                index.findByPlugins(
                        Set.of("plugin-a", "plugin-b")
                );

        assertSame(entries.get(0), result.get(0));
        assertSame(entries.get(1), result.get(1));
        assertSame(entries.get(3), result.get(2));
    }

    @Test
    void shouldReturnEmptyListWhenNoPluginIsSelected() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertTrue(index.findByPlugins(Set.of()).isEmpty());
    }

    @Test
    void shouldGroupSelectedConstraintsByModule() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        Map<String, List<VersionConstraint>> grouped =
                index.groupByModule(
                        Set.of("plugin-a", "plugin-b")
                );

        assertEquals(2, grouped.size());
        assertEquals(2, grouped.get("core").size());
        assertEquals(1, grouped.get("network").size());
        assertFalse(grouped.containsKey("ui"));
    }

    @Test
    void shouldReturnSatForCompatibleSelectedPlugins() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", ">=1.0.0"),
                        entry("plugin-b", "core", "<2.0.0"),
                        entry("plugin-c", "ui", "^3.0.0")
                );

        PluginConstraintIndex index =
                new PluginConstraintIndex(entries);

        ConstraintSolver.SolveResult result =
                index.solve(Set.of("plugin-a", "plugin-b", "plugin-c"));

        assertTrue(result.isSatisfiable());
        assertEquals(2, result.getModuleIntersections().size());
    }

    @Test
    void shouldReturnUnsatForConflictingSelectedPlugins() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0")
                );

        PluginConstraintIndex index =
                new PluginConstraintIndex(entries);

        ConstraintSolver.SolveResult result =
                index.solve(Set.of("plugin-a", "plugin-b"));

        assertFalse(result.isSatisfiable());
        assertEquals(
                List.of("core"),
                result.getUnsatisfiableModules()
        );
    }

    @Test
    void shouldIgnoreUnselectedConflictingPlugin() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0"),
                        entry("plugin-c", "core", ">=1.0.0")
                );

        PluginConstraintIndex index =
                new PluginConstraintIndex(entries);

        ConstraintSolver.SolveResult result =
                index.solve(Set.of("plugin-a", "plugin-c"));

        assertTrue(result.isSatisfiable());
    }

    @Test
    void shouldExtractUnsatCoreForSelectedPlugins() {
        List<UnsatCoreExtractor.ConstraintEntry> entries =
                List.of(
                        entry("plugin-a", "core", "<2.0.0"),
                        entry("plugin-b", "core", ">=2.0.0"),
                        entry("plugin-c", "core", ">=1.0.0")
                );

        PluginConstraintIndex index =
                new PluginConstraintIndex(entries);

        UnsatCoreExtractor.UnsatCore result =
                index.extractUnsatCore(
                        Set.of("plugin-a", "plugin-b", "plugin-c")
                );

        assertTrue(result.isMinimal());
        assertEquals(2, result.size());
        assertEquals(
                Set.of("plugin-a", "plugin-b"),
                result.getPluginIds()
        );
    }

    @Test
    void shouldReturnEmptyCoreForSatisfiableSelection() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(
                        List.of(
                                entry("plugin-a", "core", ">=1.0.0"),
                                entry("plugin-b", "core", "<2.0.0")
                        )
                );

        UnsatCoreExtractor.UnsatCore result =
                index.extractUnsatCore(
                        Set.of("plugin-a", "plugin-b")
                );

        assertTrue(result.isEmpty());
        assertFalse(result.isMinimal());
    }

    @Test
    void shouldRejectNullSelectedPluginSet() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertThrows(
                NullPointerException.class,
                () -> index.findByPlugins(null)
        );
    }

    @Test
    void shouldRejectBlankSelectedPluginId() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertThrows(
                IllegalArgumentException.class,
                () -> index.findByPlugins(
                        Set.of(" ")
                )
        );
    }

    @Test
    void shouldReturnUnmodifiableEntries() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        assertThrows(
                UnsupportedOperationException.class,
                () -> index.getEntries().clear()
        );
    }

    @Test
    void shouldReturnUnmodifiableGroupedConstraints() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(sampleEntries());

        Map<String, List<VersionConstraint>> grouped =
                index.groupByModule(Set.of("plugin-a", "plugin-b"));

        assertThrows(
                UnsupportedOperationException.class,
                () -> grouped.put("another", List.of(parse("*")))
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> grouped.get("core").clear()
        );
    }
}
