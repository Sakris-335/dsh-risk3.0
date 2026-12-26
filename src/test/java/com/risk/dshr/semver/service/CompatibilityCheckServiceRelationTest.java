package com.risk.dshr.semver.service;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.semver.solver.PluginConstraintIndex;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CompatibilityCheckServiceRelationTest {

    @Mock
    private CompatibilityRelationRepository relationRepository;

    private PluginConstraintIndex emptyIndex;
    private CompatibilityCheckService service;

    private SysUser publisher;
    private PluginVersion versionA;
    private PluginVersion versionB;

    @BeforeEach
    void setUp() {
        relationRepository = mock(CompatibilityRelationRepository.class);
        emptyIndex = new PluginConstraintIndex(List.of());

        service = new CompatibilityCheckService(
                emptyIndex,
                relationRepository
        );

        publisher = new SysUser(
                "publisher",
                "hash",
                "Publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        versionA = mock(PluginVersion.class);
        versionB = mock(PluginVersion.class);

        when(versionA.getId()).thenReturn(10L);
        when(versionB.getId()).thenReturn(20L);
    }

    @Test
    void shouldReportVerifiedManualConflictWhenConstraintsAreSat() {
        CompatibilityRelation relation = new CompatibilityRelation(
                RelationType.CONFLICT,
                versionA,
                versionB,
                "两个插件存在已确认互斥",
                "https://example.com/evidence",
                RelationSource.MANUAL,
                RelationStatus.VERIFIED,
                publisher
        );

        when(relationRepository.findManualRelationsAmongSelectedVersions(
                RelationStatus.VERIFIED,
                RelationType.CONFLICT,
                Set.of(10L, 20L)
        )).thenReturn(List.of(relation));

        CompatibilityCheckRequest request =
                new CompatibilityCheckRequest(
                        new PluginSelection(List.of("10", "20"))
                );

        CompatibilityCheckResult result = service.check(request);

        assertEquals(CompatibilityCheckResult.Status.SAT, result.getStatus());
        assertTrue(result.isSatisfiable());
        assertTrue(result.hasManualConflicts());
        assertEquals(1, result.getManualConflictFindings().size());

        CompatibilityCheckResult.ManualConflictFinding finding =
                result.getManualConflictFindings().get(0);

        assertEquals(10L, finding.getPluginVersionAId());
        assertEquals(20L, finding.getPluginVersionBId());
        assertEquals("两个插件存在已确认互斥", finding.getDescription());
        assertEquals(
                "https://example.com/evidence",
                finding.getEvidenceUrl()
        );
    }

    @Test
    void shouldNotReportPendingRelation() {
        /*
         * Repository 查询本身限定 VERIFIED。
         * 本测试模拟数据库没有返回待审核关系。
         */
        when(relationRepository.findManualRelationsAmongSelectedVersions(
                RelationStatus.VERIFIED,
                RelationType.CONFLICT,
                Set.of(10L, 20L)
        )).thenReturn(List.of());

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        new PluginSelection(List.of("10", "20"))
                )
        );

        assertEquals(CompatibilityCheckResult.Status.SAT, result.getStatus());
        assertFalse(result.hasManualConflicts());
    }

    @Test
    void shouldKeepManualConflictWhenDependencyResultIsUnknown() {
        CompatibilityRelation relation = new CompatibilityRelation(
                RelationType.CONFLICT,
                versionA,
                versionB,
                "已审核互斥",
                null,
                RelationSource.MANUAL,
                RelationStatus.VERIFIED,
                publisher
        );

        when(relationRepository.findManualRelationsAmongSelectedVersions(
                RelationStatus.VERIFIED,
                RelationType.CONFLICT,
                Set.of(10L, 20L)
        )).thenReturn(List.of(relation));

        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        new PluginSelection(List.of("10", "20")),
                        List.of("存在无法解析的依赖约束")
                )
        );

        assertEquals(CompatibilityCheckResult.Status.UNKNOWN, result.getStatus());
        assertTrue(result.hasManualConflicts());
        assertEquals(1, result.getUnknownReasons().size());
    }

    @Test
    void shouldReturnUnknownForNonNumericIdsWhenRelationRepositoryEnabled() {
        CompatibilityCheckResult result = service.check(
                new CompatibilityCheckRequest(
                        new PluginSelection(List.of("plugin-a", "plugin-b"))
                )
        );

        assertEquals(CompatibilityCheckResult.Status.UNKNOWN, result.getStatus());
        assertFalse(result.hasManualConflicts());
        assertTrue(
                result.getUnknownReasons().get(0)
                        .contains("not a valid numeric database ID")
        );

        verify(relationRepository, never())
                .findManualRelationsAmongSelectedVersions(
                        any(), any(), anyCollection()
                );
    }

    @Test
    void shouldKeepOriginalAlgorithmOnlyConstructorCompatible() {
        CompatibilityCheckService algorithmOnlyService =
                new CompatibilityCheckService(emptyIndex);

        CompatibilityCheckResult result =
                algorithmOnlyService.check(
                        new CompatibilityCheckRequest(
                                new PluginSelection(List.of("plugin-a"))
                        )
                );

        assertEquals(CompatibilityCheckResult.Status.SAT, result.getStatus());
        assertFalse(result.hasManualConflicts());
    }
}