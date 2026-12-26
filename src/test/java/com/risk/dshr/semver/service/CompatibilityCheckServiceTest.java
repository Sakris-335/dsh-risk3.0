package com.risk.dshr.semver.service;

import com.risk.dshr.semver.parser.ConstraintParser;
import com.risk.dshr.semver.solver.PluginConstraintIndex;
import com.risk.dshr.semver.solver.UnsatCoreExtractor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CompatibilityCheckServiceTest {

    private UnsatCoreExtractor.ConstraintEntry entry(
            String pluginId,
            String moduleName,
            String constraint
    ) {
        return new UnsatCoreExtractor.ConstraintEntry(
                pluginId,
                moduleName,
                ConstraintParser.parse(constraint)
        );
    }

    private PluginConstraintIndex createCompatibleIndex() {
        return new PluginConstraintIndex(List.of(
                entry("plugin-a", "shared-lib", "^1.0.0"),
                entry("plugin-b", "shared-lib", ">=1.2.0 <2.0.0")
        ));
    }

    private PluginConstraintIndex createConflictingIndex() {
        return new PluginConstraintIndex(List.of(
                entry("plugin-a", "shared-lib", "1.0.0"),
                entry("plugin-b", "shared-lib", "2.0.0")
        ));
    }

    private CompatibilityCheckService service(
            PluginConstraintIndex index
    ) {
        return new CompatibilityCheckService(index);
    }

    @Test
    void shouldRejectNullConstraintIndex() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompatibilityCheckService(null)
        );
    }

    @Test
    void shouldRejectNullRequest() {
        CompatibilityCheckService service =
                service(createCompatibleIndex());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.check(null)
        );
    }

    @Test
    void shouldRejectNullPluginSelection() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompatibilityCheckRequest(null)
        );
    }

    @Test
    void shouldRejectNullUnknownReasons() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a"),
                        null
                )
        );
    }

    @Test
    void shouldRejectNullPluginIdList() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PluginSelection(null)
        );
    }

    @Test
    void shouldRejectNullPluginId() {
        List<String> ids = new ArrayList<>();
        ids.add(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> new PluginSelection(ids)
        );
    }

    @Test
    void shouldRejectBlankPluginId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PluginSelection.of("plugin-a", " ")
        );
    }

    @Test
    void shouldRejectDuplicatePluginIds() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PluginSelection.of(
                        "plugin-a",
                        "plugin-b",
                        "plugin-a"
                )
        );
    }

    @Test
    void shouldRejectMoreThanTwentyPlugins() {
        List<String> ids = new ArrayList<>();

        for (int i = 1; i <= 21; i++) {
            ids.add("plugin-" + i);
        }

        assertThrows(
                IllegalArgumentException.class,
                () -> new PluginSelection(ids)
        );
    }

    @Test
    void shouldAcceptExactlyTwentyPlugins() {
        List<String> ids = new ArrayList<>();

        for (int i = 1; i <= 20; i++) {
            ids.add("plugin-" + i);
        }

        PluginSelection selection = new PluginSelection(ids);

        assertEquals(20, selection.size());
    }

    @Test
    void shouldPreservePluginSelectionOrder() {
        PluginSelection selection = PluginSelection.of(
                "plugin-c",
                "plugin-a",
                "plugin-b"
        );

        assertEquals(
                List.of("plugin-c", "plugin-a", "plugin-b"),
                selection.getPluginIds()
        );
    }

    @Test
    void shouldReturnImmutablePluginIds() {
        PluginSelection selection =
                PluginSelection.of("plugin-a", "plugin-b");

        assertThrows(
                UnsupportedOperationException.class,
                () -> selection.getPluginIds().add("plugin-c")
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> selection.getPluginIdSet().add("plugin-c")
        );
    }

    @Test
    void shouldReturnSatForCompatiblePlugins() {
        CompatibilityCheckService service =
                service(createCompatibleIndex());

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a", "plugin-b")
                )
        );

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                result.getStatus()
        );

        assertTrue(result.isSatisfiable());
        assertFalse(result.isUnsatisfiable());
        assertFalse(result.isUnknown());

        assertEquals(
                List.of("plugin-a", "plugin-b"),
                result.getSelectedPluginIds()
        );

        assertTrue(result.getUnsatCoreEntries().isEmpty());
        assertTrue(result.getUnknownReasons().isEmpty());
    }

    @Test
    void shouldReturnUnsatForConflictingPlugins() {
        CompatibilityCheckService service =
                service(createConflictingIndex());

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a", "plugin-b")
                )
        );

        assertEquals(
                CompatibilityCheckResult.Status.UNSAT,
                result.getStatus()
        );

        assertTrue(result.isUnsatisfiable());
        assertFalse(result.isSatisfiable());
        assertFalse(result.isUnknown());

        assertFalse(result.getUnsatCoreEntries().isEmpty());
        assertTrue(
                result.getUnsatPluginIds().contains("plugin-a")
        );
        assertTrue(
                result.getUnsatPluginIds().contains("plugin-b")
        );
        assertTrue(
                result.getUnsatModuleNames().contains("shared-lib")
        );
    }

    @Test
    void shouldNotReportConflictFromUnselectedPlugin() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(List.of(
                        entry("plugin-a", "shared-lib", "1.0.0"),
                        entry("plugin-b", "shared-lib", "2.0.0"),
                        entry("plugin-c", "shared-lib", "1.0.0")
                ));

        CompatibilityCheckService service = service(index);

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a", "plugin-c")
                )
        );

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                result.getStatus()
        );
    }

    @Test
    void shouldReturnUnknownWhenMetadataIsMissing() {
        CompatibilityCheckService service =
                service(createConflictingIndex());

        CompatibilityCheckRequest request =
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a", "plugin-b"),
                        List.of("plugin-a is missing dependency metadata.")
                );

        CompatibilityCheckResult result = service.check(request);

        assertEquals(
                CompatibilityCheckResult.Status.UNKNOWN,
                result.getStatus()
        );

        assertTrue(result.isUnknown());
        assertFalse(result.isSatisfiable());
        assertFalse(result.isUnsatisfiable());

        assertEquals(
                List.of("plugin-a is missing dependency metadata."),
                result.getUnknownReasons()
        );

        /*
         * UNKNOWN 不应生成虚假的 MUS 结果。
         */
        assertTrue(result.getUnsatCoreEntries().isEmpty());
    }

    @Test
    void shouldReturnUnknownWhenConstraintCannotBeParsed() {
        CompatibilityCheckService service =
                service(createCompatibleIndex());

        CompatibilityCheckRequest request =
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a"),
                        List.of(
                                "Unsupported dependency expression: !=1.0.0"
                        )
                );

        CompatibilityCheckResult result = service.check(request);

        assertTrue(result.isUnknown());
        assertEquals(1, result.getUnknownReasons().size());
    }

    @Test
    void shouldReturnUnknownWhenMultipleUnknownReasonsExist() {
        CompatibilityCheckService service =
                service(createCompatibleIndex());

        List<String> reasons = List.of(
                "Missing dependency metadata.",
                "Unsupported version expression."
        );

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a"),
                        reasons
                )
        );

        assertTrue(result.isUnknown());
        assertEquals(reasons, result.getUnknownReasons());
    }

    @Test
    void shouldReturnSatForEmptySelection() {
        CompatibilityCheckService service =
                service(createConflictingIndex());

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        new PluginSelection(Collections.emptyList())
                )
        );

        assertTrue(result.isSatisfiable());
        assertTrue(result.getSelectedPluginIds().isEmpty());
    }

    @Test
    void shouldNotIncludeUnselectedPluginInUnsatCore() {
        PluginConstraintIndex index =
                new PluginConstraintIndex(List.of(
                        entry("plugin-a", "shared-lib", "1.0.0"),
                        entry("plugin-b", "shared-lib", "2.0.0"),
                        entry("plugin-c", "shared-lib", "3.0.0")
                ));

        CompatibilityCheckService service = service(index);

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a", "plugin-b")
                )
        );

        assertTrue(result.isUnsatisfiable());

        assertFalse(
                result.getUnsatPluginIds().contains("plugin-c")
        );
    }

    @Test
    void shouldReturnImmutableResultCollections() {
        CompatibilityCheckService service =
                service(createConflictingIndex());

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a", "plugin-b")
                )
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getSelectedPluginIds().add("plugin-c")
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getUnsatCoreEntries().clear()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getUnsatPluginIds().add("plugin-c")
        );
    }

    @Test
    void shouldReturnImmutableUnknownReasons() {
        CompatibilityCheckService service =
                service(createCompatibleIndex());

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a"),
                        List.of("Missing metadata.")
                )
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.getUnknownReasons().add("Another reason.")
        );
    }

    @Test
    void shouldPreserveUnknownReasonsInRequest() {
        List<String> reasons = new ArrayList<>(
                List.of("Missing metadata.")
        );

        CompatibilityCheckRequest request =
                new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a"),
                        reasons
                );

        reasons.add("Changed after construction.");

        assertEquals(
                List.of("Missing metadata."),
                request.getUnknownReasons()
        );
    }

    @Test
    void shouldRejectBlankUnknownReason() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompatibilityCheckRequest(
                        PluginSelection.of("plugin-a"),
                        List.of(" ")
                )
        );
    }
}