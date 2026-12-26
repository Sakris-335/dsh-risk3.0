package com.risk.dshr.service;

import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.DependencyParseStatus;
import com.risk.dshr.entity.enums.DependencySourceType;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.semver.solver.PluginConstraintIndex;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DependencyConstraintServiceTest {

    @Mock
    private PluginDependencyRepository dependencyRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @InjectMocks
    private DependencyConstraintService service;

    private PluginVersion pluginVersion;

    @BeforeEach
    void setUp() {
        // 只创建 Mock，不进行全局 Stub。
        // 各测试根据实际调用情况单独配置 getId()。
        pluginVersion = mock(PluginVersion.class);
    }

    private PluginDependency createDependency(
            String dependencyName,
            String rawConstraint
    ) {
        PluginDependency dependency = new PluginDependency();
        dependency.setDependencyName(dependencyName);
        dependency.setRawConstraint(rawConstraint);
        dependency.setSourceType(DependencySourceType.MANUAL);
        return dependency;
    }

    @Test
    void shouldRegisterAndParseValidDependency() {
        PluginDependency dependency =
                createDependency("react", "^18.0.0");

        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.of(pluginVersion));
        when(dependencyRepository.existsByPluginVersion_IdAndDependencyName(
                100L, "react"
        )).thenReturn(false);
        when(dependencyRepository.save(any(PluginDependency.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PluginDependency result = service.registerDependency(100L, dependency);

        assertEquals(DependencyParseStatus.PARSED, result.getParseStatus());
        assertNotNull(result.getNormalizedConstraint());
        assertEquals("1.0.0", result.getParserVersion());
        assertSame(pluginVersion, result.getPluginVersion());
        assertEquals("^18.0.0", result.getRawConstraint());

        verify(dependencyRepository).save(dependency);
    }

    @Test
    void shouldPreserveRawConstraint() {
        PluginDependency dependency =
                createDependency("react", " >=18.0.0 ");

        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.of(pluginVersion));
        when(dependencyRepository.existsByPluginVersion_IdAndDependencyName(
                100L, "react"
        )).thenReturn(false);
        when(dependencyRepository.save(any(PluginDependency.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PluginDependency result = service.registerDependency(100L, dependency);

        assertEquals(">=18.0.0", result.getRawConstraint());
        assertEquals(DependencyParseStatus.PARSED, result.getParseStatus());
    }

    @Test
    void shouldMarkUnsupportedExpressionWithoutTreatingItAsParsed() {
        PluginDependency dependency =
                createDependency("react", ">=18.0.0 !=19.0.0");

        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.of(pluginVersion));
        when(dependencyRepository.existsByPluginVersion_IdAndDependencyName(
                100L, "react"
        )).thenReturn(false);
        when(dependencyRepository.save(any(PluginDependency.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PluginDependency result = service.registerDependency(100L, dependency);

        assertEquals(DependencyParseStatus.UNSUPPORTED, result.getParseStatus());
        assertNull(result.getNormalizedConstraint());
        assertNotNull(result.getRawConstraint());
    }

    @Test
    void shouldRejectNullPluginVersionId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerDependency(
                        null, createDependency("react", "^18.0.0"))
        );

        verifyNoInteractions(pluginVersionRepository, dependencyRepository);
    }

    @Test
    void shouldRejectNullDependency() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerDependency(100L, null)
        );

        verifyNoInteractions(pluginVersionRepository, dependencyRepository);
    }

    @Test
    void shouldRejectBlankDependencyName() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerDependency(
                        100L, createDependency(" ", "^18.0.0"))
        );

        verifyNoInteractions(pluginVersionRepository, dependencyRepository);
    }

    @Test
    void shouldRejectBlankRawConstraint() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerDependency(
                        100L, createDependency("react", " "))
        );

        verifyNoInteractions(pluginVersionRepository, dependencyRepository);
    }

    @Test
    void shouldRejectMissingPluginVersion() {
        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerDependency(
                        100L, createDependency("react", "^18.0.0"))
        );

        verify(dependencyRepository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateDependencyName() {
        when(pluginVersionRepository.findById(100L))
                .thenReturn(Optional.of(pluginVersion));
        when(dependencyRepository.existsByPluginVersion_IdAndDependencyName(
                100L, "react"
        )).thenReturn(true);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerDependency(
                        100L, createDependency("react", "^18.0.0"))
        );

        verify(dependencyRepository, never()).save(any());
    }

    @Test
    void shouldBuildEmptyIndexForEmptySelection() {
        PluginConstraintIndex index = service.buildIndex(Set.of());

        assertNotNull(index);
        assertTrue(index.getEntries().isEmpty());

        verifyNoInteractions(dependencyRepository);
    }

    @Test
    void shouldRejectNullSelectionWhenBuildingIndex() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.buildIndex(null)
        );

        verifyNoInteractions(dependencyRepository);
    }

    @Test
    void shouldBuildIndexFromParsedDependencies() {
        when(pluginVersion.getId()).thenReturn(100L);

        PluginDependency dependency =
                createDependency("react", "^18.0.0");
        dependency.setPluginVersion(pluginVersion);
        dependency.setParseStatus(DependencyParseStatus.PARSED);

        when(dependencyRepository.findByPluginVersion_IdInAndParseStatus(
                Set.of(100L), DependencyParseStatus.PARSED
        )).thenReturn(List.of(dependency));

        PluginConstraintIndex index = service.buildIndex(Set.of(100L));

        assertEquals(1, index.getEntries().size());
        assertEquals("100", index.getEntries().get(0).getPluginId());
        assertEquals("react", index.getEntries().get(0).getModuleName());
    }

    @Test
    void shouldReturnUnknownReasonForUnsupportedDependency() {
        when(pluginVersion.getId()).thenReturn(100L);

        PluginDependency dependency =
                createDependency("react", ">=18.0.0 !=19.0.0");
        dependency.setPluginVersion(pluginVersion);
        dependency.setParseStatus(DependencyParseStatus.UNSUPPORTED);

        when(dependencyRepository.findByPluginVersion_IdIn(Set.of(100L)))
                .thenReturn(List.of(dependency));

        List<String> reasons = service.findUnknownReasons(Set.of(100L));

        assertEquals(1, reasons.size());
        assertTrue(reasons.get(0).contains("react"));
        assertTrue(reasons.get(0).contains("UNSUPPORTED"));
    }

    @Test
    void shouldReturnNoUnknownReasonForParsedDependencies() {
        PluginDependency dependency =
                createDependency("react", "^18.0.0");
        dependency.setPluginVersion(pluginVersion);
        dependency.setParseStatus(DependencyParseStatus.PARSED);

        when(dependencyRepository.findByPluginVersion_IdIn(Set.of(100L)))
                .thenReturn(List.of(dependency));

        List<String> reasons = service.findUnknownReasons(Set.of(100L));

        assertTrue(reasons.isEmpty());
    }

    @Test
    void shouldReturnEmptyUnknownReasonsForEmptySelection() {
        List<String> reasons = service.findUnknownReasons(Set.of());

        assertTrue(reasons.isEmpty());
        verifyNoInteractions(dependencyRepository);
    }
}
