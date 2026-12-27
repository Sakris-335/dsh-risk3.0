package com.risk.dshr.service;

import com.risk.dshr.entity.AuditLog;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.AuditLogRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.AuditLogPageResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    private AuditLogService auditLogService;

    private SysUser admin;

    private final CurrentUser adminUser =
            new CurrentUser(1L, "audit-admin", UserRole.ADMIN);

    private final CurrentUser publisherUser =
            new CurrentUser(2L, "audit-publisher", UserRole.PUBLISHER);

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(
                auditLogRepository,
                sysUserRepository
        );

        admin = new SysUser(
                "audit-admin",
                "not-a-real-password-hash",
                "Audit Admin",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void shouldCreateAuditLogForOperator() {
        when(sysUserRepository.findById(1L))
                .thenReturn(Optional.of(admin));

        auditLogService.record(
                adminUser,
                "REVIEW.APPROVE",
                "PLUGIN",
                100L,
                "管理员审核通过"
        );

        ArgumentCaptor<AuditLog> captor =
                ArgumentCaptor.forClass(AuditLog.class);

        verify(auditLogRepository).save(captor.capture());

        AuditLog saved = captor.getValue();

        assertSame(admin, saved.getOperator());
        assertEquals("REVIEW.APPROVE", saved.getAction());
        assertEquals("PLUGIN", saved.getTargetType());
        assertEquals(100L, saved.getTargetId());
        assertEquals("管理员审核通过", saved.getDetailSummary());
        assertNotNull(saved.getCreatedAt());

        // 单元测试没有 HTTP 请求上下文时，来源 IP 应为空。
        assertNull(saved.getClientIp());
    }

    @Test
    void shouldReturnPagedAuditLogsForAdmin() {
        AuditLog log = AuditLog.create(
                admin,
                "REVIEW.APPROVE",
                "PLUGIN",
                100L,
                "管理员审核通过",
                "127.0.0.1"
        );

        when(auditLogRepository.search(
                eq(1L),
                eq("REVIEW.APPROVE"),
                eq(100L),
                isNull(),
                isNull(),
                isNull(),
                any(PageRequest.class)
        )).thenReturn(new PageImpl<>(
                List.of(log),
                PageRequest.of(0, 10),
                1
        ));

        AuditLogPageResponse result = auditLogService.findPage(
                adminUser,
                0,
                10,
                1L,
                "REVIEW.APPROVE",
                100L,
                null,
                null,
                null
        );

        assertEquals(0, result.page());
        assertEquals(10, result.size());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());
        assertTrue(result.first());
        assertTrue(result.last());
        assertEquals(1, result.content().size());

        assertEquals(
                "REVIEW.APPROVE",
                result.content().get(0).action()
        );
        assertEquals(
                "audit-admin",
                result.content().get(0).operatorUsername()
        );
    }

    @Test
    void publisherShouldNotQueryAuditLogs() {
        assertThrows(
                AccessDeniedException.class,
                () -> auditLogService.findPage(
                        publisherUser,
                        0,
                        10,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                )
        );

        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void shouldRejectPageSizeGreaterThanFifty() {
        assertThrows(
                IllegalArgumentException.class,
                () -> auditLogService.findPage(
                        adminUser,
                        0,
                        51,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                )
        );

        verifyNoInteractions(auditLogRepository);
    }
}