package com.risk.dshr.service;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.DependencyParseStatus;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DependencyConstraintUnknownReasonTest {

    private PluginDependencyRepository dependencyRepository;

    private PluginVersionRepository pluginVersionRepository;

    private DependencyConstraintService service;

    @BeforeEach
    void setUp() {
        dependencyRepository =
                mock(PluginDependencyRepository.class);

        pluginVersionRepository =
                mock(PluginVersionRepository.class);

        service = new DependencyConstraintService(
                dependencyRepository,
                pluginVersionRepository
        );
    }

    @Test
    void shouldReportUnknownWhenParsedRawConstraintCannotBeParsedAgain() {
        PluginDependency dependency =
                mock(PluginDependency.class);

        PluginVersion pluginVersion =
                mock(PluginVersion.class);

        when(pluginVersion.getId()).thenReturn(100L);

        when(dependency.getPluginVersion())
                .thenReturn(pluginVersion);

        when(dependency.getDependencyName())
                .thenReturn("core-module");

        when(dependency.getParseStatus())
                .thenReturn(DependencyParseStatus.PARSED);

        when(dependency.getRawConstraint())
                .thenReturn("this-is-not-a-valid-version");

        when(dependencyRepository.findByPluginVersion_IdIn(
                Set.of(100L)
        )).thenReturn(List.of(dependency));

        List<String> reasons =
                service.findUnknownReasons(Set.of(100L));

        assertFalse(reasons.isEmpty());
        assertEquals(1, reasons.size());
        assertEquals(
                true,
                reasons.get(0).contains("重新解析失败")
        );
    }

    @Test
    void shouldReportUnknownWhenParseStatusIsUnsupported() {
        PluginDependency dependency =
                mock(PluginDependency.class);

        PluginVersion pluginVersion =
                mock(PluginVersion.class);

        when(pluginVersion.getId()).thenReturn(100L);

        when(dependency.getPluginVersion())
                .thenReturn(pluginVersion);

        when(dependency.getDependencyName())
                .thenReturn("unsupported-module");

        when(dependency.getParseStatus())
                .thenReturn(DependencyParseStatus.UNSUPPORTED);

        when(dependencyRepository.findByPluginVersion_IdIn(
                Set.of(100L)
        )).thenReturn(List.of(dependency));

        List<String> reasons =
                service.findUnknownReasons(Set.of(100L));

        assertFalse(reasons.isEmpty());
        assertEquals(1, reasons.size());
        assertEquals(
                true,
                reasons.get(0).contains("UNSUPPORTED")
        );
    }

    @Test
    void shouldReturnEmptyWhenThereAreNoDependencies() {
        when(dependencyRepository.findByPluginVersion_IdIn(
                Set.of(100L)
        )).thenReturn(List.of());

        List<String> reasons =
                service.findUnknownReasons(Set.of(100L));

        assertEquals(List.of(), reasons);
    }
}