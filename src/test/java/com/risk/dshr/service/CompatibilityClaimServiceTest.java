package com.risk.dshr.service;

import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.CompatibilityClaimRepository;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompatibilityClaimServiceTest {

    @Mock
    private CompatibilityClaimRepository claimRepository;

    @Mock
    private PluginVersionRepository pluginVersionRepository;

    @Mock
    private DshVersionRepository dshVersionRepository;

    @Mock
    private SysUserRepository userRepository;

    @InjectMocks
    private CompatibilityClaimService service;

    private SysUser publisher;
    private SysUser admin;
    private PluginVersion pluginVersion;
    private DshVersion dshVersion;

    @BeforeEach
    void setUp() {
        publisher = new SysUser(
                "publisher",
                "hashed-password",
                "测试发布者",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        admin = new SysUser(
                "admin",
                "hashed-password",
                "测试管理员",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        pluginVersion = new PluginVersion(
                "1.0.0", "1.0.0", null, null, null,
                PluginVersionStatus.ACTIVE
        );
        dshVersion = new DshVersion(
                "1.0.0", DshVersionChannel.STABLE, null, null,
                DshVersionStatus.ACTIVE
        );
    }

    private CompatibilityClaim createClaim() {
        CompatibilityClaim claim = new CompatibilityClaim();
        claim.setSupportStatus(ClaimSupportStatus.SUPPORTED);
        claim.setSourceType(ClaimSourceType.MANUAL);
        claim.setEvidenceUrl("https://example.com/evidence");
        return claim;
    }

    @Test
    void shouldRegisterClaimAndForcePendingStatus() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(2L)).thenReturn(Optional.of(pluginVersion));
        when(dshVersionRepository.findById(3L)).thenReturn(Optional.of(dshVersion));
        when(claimRepository.existsByPluginVersion_IdAndDshVersion_Id(2L, 3L))
                .thenReturn(false);
        when(claimRepository.save(any(CompatibilityClaim.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CompatibilityClaim claim = createClaim();
        claim.setReviewStatus(ClaimReviewStatus.REJECTED);

        CompatibilityClaim result = service.registerClaim(1L, 2L, 3L, claim);

        assertEquals(ClaimReviewStatus.PENDING, result.getReviewStatus());
        assertEquals(ClaimSupportStatus.SUPPORTED, result.getSupportStatus());
        assertSame(publisher, result.getCreatedBy());
        assertSame(pluginVersion, result.getPluginVersion());
        assertSame(dshVersion, result.getDshVersion());
        assertNull(result.getReviewedBy());
        assertNull(result.getReviewedAt());

        verify(claimRepository).save(claim);
    }

    @Test
    void shouldRejectNullPublisherId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(null, 2L, 3L, createClaim())
        );

        verifyNoInteractions(
                userRepository, pluginVersionRepository,
                dshVersionRepository, claimRepository
        );
    }

    @Test
    void shouldRejectNullClaim() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(1L, 2L, 3L, null)
        );

        verifyNoInteractions(
                userRepository, pluginVersionRepository,
                dshVersionRepository, claimRepository
        );
    }

    @Test
    void shouldRejectClaimWithoutSupportStatus() {
        CompatibilityClaim claim = createClaim();
        claim.setSupportStatus(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(1L, 2L, 3L, claim)
        );

        verifyNoInteractions(
                userRepository, pluginVersionRepository,
                dshVersionRepository, claimRepository
        );
    }

    @Test
    void shouldRejectInactivePublisher() {
        SysUser inactivePublisher = new SysUser(
                "inactive",
                "hashed-password",
                "停用发布者",
                UserRole.PUBLISHER,
                UserStatus.DISABLED
        );

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(inactivePublisher));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(1L, 2L, 3L, createClaim())
        );

        verifyNoInteractions(
                pluginVersionRepository, dshVersionRepository, claimRepository
        );
    }

    @Test
    void shouldRejectNonPublisher() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(1L, 2L, 3L, createClaim())
        );

        verifyNoInteractions(
                pluginVersionRepository, dshVersionRepository, claimRepository
        );
    }

    @Test
    void shouldRejectMissingPluginVersion() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(2L)).thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(1L, 2L, 3L, createClaim())
        );

        verifyNoInteractions(dshVersionRepository, claimRepository);
    }

    @Test
    void shouldRejectMissingDshVersion() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(2L))
                .thenReturn(Optional.of(pluginVersion));
        when(dshVersionRepository.findById(3L)).thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(1L, 2L, 3L, createClaim())
        );

        verify(claimRepository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateClaim() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(2L))
                .thenReturn(Optional.of(pluginVersion));
        when(dshVersionRepository.findById(3L))
                .thenReturn(Optional.of(dshVersion));
        when(claimRepository.existsByPluginVersion_IdAndDshVersion_Id(2L, 3L))
                .thenReturn(true);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(1L, 2L, 3L, createClaim())
        );

        verify(claimRepository, never()).save(any());
    }

    @Test
    void shouldApprovePendingClaim() {
        CompatibilityClaim claim = createClaim();
        claim.setReviewStatus(ClaimReviewStatus.PENDING);

        when(userRepository.findById(10L)).thenReturn(Optional.of(admin));
        when(claimRepository.findById(20L)).thenReturn(Optional.of(claim));
        when(claimRepository.save(any(CompatibilityClaim.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CompatibilityClaim result =
                service.reviewClaim(10L, 20L, ClaimReviewStatus.VERIFIED);

        assertEquals(ClaimReviewStatus.VERIFIED, result.getReviewStatus());
        assertSame(admin, result.getReviewedBy());
        assertNotNull(result.getReviewedAt());
    }

    @Test
    void shouldRejectClaimReviewByPublisher() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(publisher));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.reviewClaim(10L, 20L, ClaimReviewStatus.VERIFIED)
        );

        verifyNoInteractions(claimRepository);
    }

    @Test
    void shouldRejectReviewWithPendingStatus() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.reviewClaim(10L, 20L, ClaimReviewStatus.PENDING)
        );

        verifyNoInteractions(userRepository, claimRepository);
    }

    @Test
    void shouldRejectReviewOfAlreadyReviewedClaim() {
        CompatibilityClaim claim = createClaim();
        claim.setReviewStatus(ClaimReviewStatus.VERIFIED);

        when(userRepository.findById(10L)).thenReturn(Optional.of(admin));
        when(claimRepository.findById(20L)).thenReturn(Optional.of(claim));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.reviewClaim(10L, 20L, ClaimReviewStatus.REJECTED)
        );

        verify(claimRepository, never()).save(any());
    }

    @Test
    void shouldRejectClaimForArchivedDshVersion() {
        DshVersion archivedVersion = new DshVersion(
                "0.9.0",
                DshVersionChannel.STABLE,
                null,
                null,
                DshVersionStatus.ARCHIVED
        );

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(publisher));
        when(pluginVersionRepository.findById(2L))
                .thenReturn(Optional.of(pluginVersion));
        when(dshVersionRepository.findById(3L))
                .thenReturn(Optional.of(archivedVersion));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerClaim(
                        1L, 2L, 3L, createClaim()
                )
        );

        verify(claimRepository, never()).save(any());
    }
}
