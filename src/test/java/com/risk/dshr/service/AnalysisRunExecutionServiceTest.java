package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.service.dto.AnalysisRunResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnalysisRunExecutionServiceTest {

    @Mock
    private AnalysisRunRepository analysisRunRepository;

    @Mock
    private ConstraintConflictRepository conflictRepository;

    @Mock
    private ConstraintConflictMemberRepository conflictMemberRepository;

    @Mock
    private ReviewTaskRepository reviewTaskRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private PluginDependencyRepository dependencyRepository;

    @Mock
    private ImportBatchRepository importBatchRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    private AnalysisRunExecutionService service;

    private AnalysisRun run;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(
                any(TransactionDefinition.class)
        )).thenReturn(transactionStatus);

        doNothing().when(transactionManager).commit(any());
        doNothing().when(transactionManager).rollback(any());

        service = new AnalysisRunExecutionService(
                analysisRunRepository,
                conflictRepository,
                conflictMemberRepository,
                reviewTaskRepository,
                pluginVersionRepository,
                dependencyRepository,
                importBatchRepository,
                transactionManager
        );

        run = new AnalysisRun(
                "test-dataset",
                "1.0.0",
                "M4-1.0.0",
                mock(SysUser.class),
                null
        );

        when(analysisRunRepository.findById(1L))
                .thenReturn(Optional.of(run));

        when(analysisRunRepository.saveAndFlush(any(AnalysisRun.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(conflictRepository.saveAndFlush(
                any(ConstraintConflict.class)
        )).thenAnswer(invocation -> invocation.getArgument(0));

        when(conflictMemberRepository.saveAll(
                any(Iterable.class)
        )).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private PluginVersion createPluginVersion(
            long id,
            String pluginName,
            String version
    ) {
        Plugin plugin = mock(Plugin.class);
        when(plugin.getName()).thenReturn(pluginName);

        PluginVersion pluginVersion = mock(PluginVersion.class);
        when(pluginVersion.getId()).thenReturn(id);
        when(pluginVersion.getPlugin()).thenReturn(plugin);
        when(pluginVersion.getVersion()).thenReturn(version);

        return pluginVersion;
    }

    private PluginDependency createDependency(
            long id,
            PluginVersion pluginVersion,
            String moduleName,
            String rawConstraint,
            DependencyParseStatus parseStatus
    ) {
        PluginDependency dependency = mock(PluginDependency.class);

        when(dependency.getId()).thenReturn(id);
        when(dependency.getPluginVersion()).thenReturn(pluginVersion);
        when(dependency.getDependencyName()).thenReturn(moduleName);
        when(dependency.getRawConstraint()).thenReturn(rawConstraint);
        when(dependency.getParseStatus()).thenReturn(parseStatus);

        return dependency;
    }

    private void mockFormalScope(
            List<PluginVersion> versions,
            List<PluginDependency> dependencies
    ) {
        when(pluginVersionRepository.findEligibleVersionsWithPlugin(
                PluginVersionStatus.ACTIVE,
                PluginStatus.PUBLISHED
        )).thenReturn(versions);

        when(dependencyRepository.findAllForAnalysis(
                anyCollection()
        )).thenReturn(dependencies);
    }

    @Test
    void shouldExtractAndPersistRepresentativeMusForEmptyIntersection() {
        PluginVersion versionA =
                createPluginVersion(101L, "plugin-a", "1.0.0");

        PluginVersion versionB =
                createPluginVersion(102L, "plugin-b", "1.0.0");

        PluginDependency dependencyA = createDependency(
                201L,
                versionA,
                "react",
                ">=2.0.0 <3.0.0",
                DependencyParseStatus.PARSED
        );

        PluginDependency dependencyB = createDependency(
                202L,
                versionB,
                "react",
                ">=4.0.0 <5.0.0",
                DependencyParseStatus.PARSED
        );

        mockFormalScope(
                List.of(versionA, versionB),
                List.of(dependencyA, dependencyB)
        );

        AnalysisRunResponse response = service.execute(1L);

        assertEquals(AnalysisRunStatus.COMPLETED, response.status());
        assertEquals(2, response.pluginCount());
        assertEquals(2, response.dependencyCount());
        assertEquals(0, response.unknownDependencyCount());
        assertEquals(1, response.groupCount());
        assertEquals(1, response.candidateCount());

        ArgumentCaptor<ConstraintConflict> conflictCaptor =
                ArgumentCaptor.forClass(ConstraintConflict.class);

        verify(conflictRepository).saveAndFlush(
                conflictCaptor.capture()
        );

        assertEquals(
                "react",
                conflictCaptor.getValue().getDependencyName()
        );

        assertEquals(
                ConstraintConflictType.EMPTY_INTERSECTION,
                conflictCaptor.getValue().getConflictType()
        );

        ArgumentCaptor<Iterable<ConstraintConflictMember>> membersCaptor =
                ArgumentCaptor.forClass(Iterable.class);

        verify(conflictMemberRepository).saveAll(
                membersCaptor.capture()
        );

        int memberCount = 0;
        for (ConstraintConflictMember ignored : membersCaptor.getValue()) {
            memberCount++;
        }

        assertEquals(2, memberCount);

        verify(reviewTaskRepository).saveAndFlush(
                argThat(task ->
                        task.getTargetType()
                                == ReviewTargetType.CONSTRAINT_CONFLICT
                                && task.getStatus()
                                == ReviewTaskStatus.PENDING
                )
        );
    }

    @Test
    void shouldCountUnsupportedDependencyAsUnknownWithoutSolvingIt() {
        PluginVersion version =
                createPluginVersion(101L, "plugin-a", "1.0.0");

        PluginDependency unsupported = createDependency(
                201L,
                version,
                "react",
                ">=18.0.0 !=19.0.0",
                DependencyParseStatus.UNSUPPORTED
        );

        mockFormalScope(
                List.of(version),
                List.of(unsupported)
        );

        AnalysisRunResponse response = service.execute(1L);

        assertEquals(AnalysisRunStatus.PARTIAL, response.status());
        assertEquals(0, response.dependencyCount());
        assertEquals(1, response.unknownDependencyCount());
        assertEquals(0, response.groupCount());
        assertEquals(0, response.candidateCount());

        verify(conflictRepository, never())
                .saveAndFlush(any(ConstraintConflict.class));
    }

    @Test
    void shouldCountReparseFailureAsUnknownEvenWhenStatusIsParsed() {
        PluginVersion version =
                createPluginVersion(101L, "plugin-a", "1.0.0");

        PluginDependency invalid = createDependency(
                201L,
                version,
                "react",
                ">=not-a-version",
                DependencyParseStatus.PARSED
        );

        mockFormalScope(
                List.of(version),
                List.of(invalid)
        );

        AnalysisRunResponse response = service.execute(1L);

        assertEquals(AnalysisRunStatus.PARTIAL, response.status());
        assertEquals(0, response.dependencyCount());
        assertEquals(1, response.unknownDependencyCount());

        verify(conflictRepository, never())
                .saveAndFlush(any(ConstraintConflict.class));
    }

    @Test
    void shouldNotCreateCandidateWhenCommonModuleIntersectionIsSatisfiable() {
        PluginVersion versionA =
                createPluginVersion(101L, "plugin-a", "1.0.0");

        PluginVersion versionB =
                createPluginVersion(102L, "plugin-b", "1.0.0");

        PluginDependency dependencyA = createDependency(
                201L,
                versionA,
                "react",
                ">=18.0.0 <20.0.0",
                DependencyParseStatus.PARSED
        );

        PluginDependency dependencyB = createDependency(
                202L,
                versionB,
                "react",
                ">=19.0.0 <21.0.0",
                DependencyParseStatus.PARSED
        );

        mockFormalScope(
                List.of(versionA, versionB),
                List.of(dependencyA, dependencyB)
        );

        AnalysisRunResponse response = service.execute(1L);

        assertEquals(AnalysisRunStatus.COMPLETED, response.status());
        assertEquals(2, response.dependencyCount());
        assertEquals(1, response.groupCount());
        assertEquals(0, response.candidateCount());

        verify(conflictRepository, never())
                .saveAndFlush(any(ConstraintConflict.class));

        verifyNoInteractions(conflictMemberRepository);
    }

    @Test
    void shouldAnalyzeImportedBatchWithoutRequiringPluginPublished() {
        ImportBatch batch = mock(ImportBatch.class);
        when(batch.getId()).thenReturn(88L);
        when(batch.getStatus()).thenReturn(ImportBatchStatus.COMPLETED);

        AnalysisRun batchRun = new AnalysisRun(
                "import-batch-88",
                "1.0.0",
                "M4-1.0.0",
                null,
                batch
        );

        when(analysisRunRepository.findById(2L))
                .thenReturn(Optional.of(batchRun));

        PluginVersion importedVersion =
                createPluginVersion(501L, "imported-plugin", "1.0.0");

        when(importBatchRepository.findById(88L))
                .thenReturn(Optional.of(batch));

        when(pluginVersionRepository.findActiveVersionsForImportBatch(
                88L,
                ImportDetailStatus.IMPORTED,
                PluginVersionStatus.ACTIVE
        )).thenReturn(List.of(importedVersion));

        when(dependencyRepository.findAllForAnalysis(
                anyCollection()
        )).thenReturn(List.of());

        AnalysisRunResponse response = service.execute(2L);

        assertEquals(AnalysisRunStatus.COMPLETED, response.status());
        assertEquals(1, response.pluginCount());

        verify(pluginVersionRepository).findActiveVersionsForImportBatch(
                88L,
                ImportDetailStatus.IMPORTED,
                PluginVersionStatus.ACTIVE
        );

        verify(pluginVersionRepository, never())
                .findEligibleVersionsWithPlugin(
                        PluginVersionStatus.ACTIVE,
                        PluginStatus.PUBLISHED
                );
    }
}