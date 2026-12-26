package com.risk.dshr.service;

import tools.jackson.databind.ObjectMapper;
import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.ClaimSupportStatus;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import com.risk.dshr.service.dto.CombinationCheckResponse.HostCompatibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CombinationCompatibilityCheckServiceTest {

    private SysUserRepository sysUserRepository;

    private DshVersionRepository dshVersionRepository;

    private PluginVersionRepository pluginVersionRepository;

    private DependencyConstraintService dependencyConstraintService;

    private CompatibilityClaimService compatibilityClaimService;

    private CompatibilityRelationRepository compatibilityRelationRepository;

    private CheckRecordService checkRecordService;

    private CombinationCompatibilityCheckService service;

    private SysUser user;

    private DshVersion dshVersion;

    private PluginVersion pluginVersion;

    private Plugin plugin;

    private com.risk.dshr.entity.CheckRecord savedRecord;

    @BeforeEach
    void setUp() {
        sysUserRepository = mock(SysUserRepository.class);
        dshVersionRepository = mock(DshVersionRepository.class);
        pluginVersionRepository = mock(PluginVersionRepository.class);

        dependencyConstraintService =
                mock(DependencyConstraintService.class);

        compatibilityClaimService =
                mock(CompatibilityClaimService.class);

        compatibilityRelationRepository =
                mock(CompatibilityRelationRepository.class);

        checkRecordService = mock(CheckRecordService.class);

        service = new CombinationCompatibilityCheckService(
                sysUserRepository,
                dshVersionRepository,
                pluginVersionRepository,
                dependencyConstraintService,
                compatibilityClaimService,
                compatibilityRelationRepository,
                checkRecordService,
                new ObjectMapper()
        );

        user = mock(SysUser.class);
        dshVersion = mock(DshVersion.class);
        pluginVersion = mock(PluginVersion.class);
        plugin = mock(Plugin.class);
        savedRecord = mock(com.risk.dshr.entity.CheckRecord.class);

        when(user.getId()).thenReturn(1L);

        when(dshVersion.getId()).thenReturn(10L);
        when(dshVersion.getVersion()).thenReturn("1.0.0");
        when(dshVersion.getStatus()).thenReturn(
                DshVersionStatus.ACTIVE
        );

        when(pluginVersion.getId()).thenReturn(100L);
        when(pluginVersion.getVersion()).thenReturn("1.2.0");
        when(pluginVersion.getStatus()).thenReturn(
                PluginVersionStatus.ACTIVE
        );
        when(pluginVersion.getPlugin()).thenReturn(plugin);

        when(plugin.getId()).thenReturn(200L);
        when(plugin.getName()).thenReturn("test-plugin");
        when(plugin.getStatus()).thenReturn(PluginStatus.PUBLISHED);

        when(savedRecord.getId()).thenReturn(999L);

        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(user));

        when(dshVersionRepository.findById(10L))
                .thenReturn(Optional.of(dshVersion));

        when(pluginVersionRepository.findAllById(any()))
                .thenReturn(List.of(pluginVersion));

        when(dependencyConstraintService.buildIndex(any()))
                .thenReturn(
                        new com.risk.dshr.semver.solver.PluginConstraintIndex(
                                List.of()
                        )
                );

        when(dependencyConstraintService.findUnknownReasons(any()))
                .thenReturn(List.of());

        when(compatibilityClaimService.findClaimsByDshVersion(10L))
                .thenReturn(List.of());

        /*
         * 实际 CompatibilityCheckService 会通过此 Repository
         * 查询选中插件版本之间的已审核人工互斥关系。
         *
         * 默认没有人工互斥关系。
         */
        when(compatibilityRelationRepository
                .findManualRelationsAmongSelectedVersions(
                        eq(RelationStatus.VERIFIED),
                        eq(RelationType.CONFLICT),
                        anyCollection()
                ))
                .thenReturn(List.of());

        when(checkRecordService.saveCheckRecord(any()))
                .thenReturn(savedRecord);
    }

    @Test
    void shouldReturnSatWhenHostClaimIsVerifiedSupported() {
        CompatibilityClaim claim = mock(CompatibilityClaim.class);

        when(claim.getPluginVersion()).thenReturn(pluginVersion);
        when(claim.getReviewStatus()).thenReturn(
                ClaimReviewStatus.VERIFIED
        );
        when(claim.getSupportStatus()).thenReturn(
                ClaimSupportStatus.SUPPORTED
        );

        when(compatibilityClaimService.findClaimsByDshVersion(10L))
                .thenReturn(List.of(claim));

        CombinationCheckResponse response =
                service.checkAndSave(
                        new CombinationCheckRequest(
                                1L,
                                10L,
                                List.of(100L)
                        )
                );

        assertNotNull(response);
        assertEquals(999L, response.recordId());

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus()
        );

        assertEquals(
                HostCompatibility.SUPPORTED,
                response.hostCompatibility()
        );

        assertEquals(
                CheckVerdict.SAT,
                response.verdict()
        );
    }

    @Test
    void shouldKeepAlgorithmSatWhenHostClaimIsMissing() {
        /*
         * 没有宿主声明。
         *
         * CSP 约束索引为空，且没有依赖解析未知原因，
         * 因此算法结果应该是 SAT。
         *
         * 宿主状态独立为 UNKNOWN。
         */
        when(compatibilityClaimService.findClaimsByDshVersion(10L))
                .thenReturn(List.of());

        CombinationCheckResponse response =
                service.checkAndSave(
                        new CombinationCheckRequest(
                                1L,
                                10L,
                                List.of(100L)
                        )
                );

        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus()
        );

        assertEquals(
                HostCompatibility.UNKNOWN,
                response.hostCompatibility()
        );

        assertEquals(
                CheckVerdict.UNKNOWN,
                response.verdict()
        );

        assertFalse(response.unknownReasons().isEmpty());

        assertNotNull(response.recordId());
    }

    @Test
    void shouldReturnUnknownWhenDependencyConstraintIsUnknown() {
        /*
         * 依赖约束本身存在解析未知原因。
         * 这类未知原因才应传入 CompatibilityCheckRequest。
         */
        when(dependencyConstraintService.findUnknownReasons(any()))
                .thenReturn(
                        List.of("插件版本 100 的依赖约束解析失败")
                );

        CompatibilityClaim claim = mock(CompatibilityClaim.class);

        when(claim.getPluginVersion()).thenReturn(pluginVersion);
        when(claim.getReviewStatus()).thenReturn(
                ClaimReviewStatus.VERIFIED
        );
        when(claim.getSupportStatus()).thenReturn(
                ClaimSupportStatus.SUPPORTED
        );

        when(compatibilityClaimService.findClaimsByDshVersion(10L))
                .thenReturn(List.of(claim));

        CombinationCheckResponse response =
                service.checkAndSave(
                        new CombinationCheckRequest(
                                1L,
                                10L,
                                List.of(100L)
                        )
                );

        assertEquals(
                CompatibilityCheckResult.Status.UNKNOWN,
                response.algorithmStatus()
        );

        assertEquals(
                HostCompatibility.SUPPORTED,
                response.hostCompatibility()
        );

        assertEquals(
                CheckVerdict.UNKNOWN,
                response.verdict()
        );

        assertFalse(response.unknownReasons().isEmpty());
    }

    @Test
    void shouldNotTreatUnsupportedHostAsCspUnsat() {
        CompatibilityClaim claim = mock(CompatibilityClaim.class);

        when(claim.getId()).thenReturn(501L);
        when(claim.getPluginVersion()).thenReturn(pluginVersion);
        when(claim.getReviewStatus()).thenReturn(
                ClaimReviewStatus.VERIFIED
        );
        when(claim.getSupportStatus()).thenReturn(
                ClaimSupportStatus.UNSUPPORTED
        );

        when(compatibilityClaimService.findClaimsByDshVersion(10L))
                .thenReturn(List.of(claim));

        CombinationCheckResponse response =
                service.checkAndSave(
                        new CombinationCheckRequest(
                                1L,
                                10L,
                                List.of(100L)
                        )
                );

        /*
         * CSP 本身仍然满足。
         */
        assertEquals(
                CompatibilityCheckResult.Status.SAT,
                response.algorithmStatus()
        );

        /*
         * 宿主明确不支持。
         */
        assertEquals(
                HostCompatibility.UNSUPPORTED,
                response.hostCompatibility()
        );

        /*
         * 历史综合结论为 UNKNOWN，
         * 不能错误标记成 UNSAT。
         */
        assertEquals(
                CheckVerdict.UNKNOWN,
                response.verdict()
        );

        assertEquals(1, response.findings().size());

        assertEquals(
                com.risk.dshr.entity.enums.FindingType.HOST_UNSUPPORTED,
                response.findings().get(0).findingType()
        );
    }

    @Test
    void shouldRejectEmptyPluginSelection() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.checkAndSave(
                        new CombinationCheckRequest(
                                1L,
                                10L,
                                List.of()
                        )
                )
        );
    }

    @Test
    void shouldRejectDuplicatePluginVersionIds() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.checkAndSave(
                        new CombinationCheckRequest(
                                1L,
                                10L,
                                List.of(100L, 100L)
                        )
                )
        );
    }

    @Test
    void shouldRejectPluginWhenParentPluginIsNotPublished() {
        when(plugin.getStatus()).thenReturn(PluginStatus.PENDING);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.checkAndSave(
                        new CombinationCheckRequest(
                                1L,
                                10L,
                                List.of(100L)
                        )
                )
        );

        assertEquals(
                "插件主体 200 未处于 PUBLISHED 状态，不能参与正式组合检测",
                exception.getMessage()
        );

        verify(dependencyConstraintService, org.mockito.Mockito.never())
                .buildIndex(any());

        verify(checkRecordService, org.mockito.Mockito.never())
                .saveCheckRecord(any());
    }
}