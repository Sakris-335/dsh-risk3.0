package com.risk.dshr.controller;

import com.risk.dshr.config.SecurityConfig;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.AuditLogService;
import com.risk.dshr.service.dto.AuditLogPageResponse;
import com.risk.dshr.service.dto.AuditLogResponse;
import com.risk.dshr.entity.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuditLogController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class AuditLogControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditLogService auditLogService;

    /*
     * 不 mock JwtAuthenticationFilter。
     * 测试通过 authentication(...) 注入认证对象。
     */
    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private SysUserRepository sysUserRepository;

    private CurrentUser admin() {
        return new CurrentUser(
                1L,
                "audit-admin",
                UserRole.ADMIN
        );
    }

    private CurrentUser publisher() {
        return new CurrentUser(
                2L,
                "audit-publisher",
                UserRole.PUBLISHER
        );
    }

    private RequestPostProcessor authenticatedAs(CurrentUser user) {
        String authority = "ROLE_" + user.role().name();

        var authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        user,
                        null,
                        List.of(new SimpleGrantedAuthority(authority))
                );

        return authentication(authentication);
    }

    private AuditLogPageResponse pageResponse() {
        AuditLogResponse item = new AuditLogResponse(
                10L,
                1L,
                "audit-admin",
                "REVIEW.APPROVE",
                "PLUGIN",
                100L,
                "管理员审核通过",
                "127.0.0.1",
                LocalDateTime.of(2026, 12, 26, 10, 30)
        );

        return new AuditLogPageResponse(
                0,
                10,
                1,
                1,
                true,
                true,
                List.of(item)
        );
    }

    @Test
    void adminShouldQueryAuditLogs() throws Exception {
        when(auditLogService.findPage(
                any(CurrentUser.class),
                eq(0),
                eq(10),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                isNull()
        )).thenReturn(pageResponse());

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath(
                        "$.data.content[0].action"
                ).value("REVIEW.APPROVE"))
                .andExpect(jsonPath(
                        "$.data.content[0].operatorUsername"
                ).value("audit-admin"))
                .andExpect(jsonPath(
                        "$.data.content[0].targetId"
                ).value(100));

        verify(auditLogService).findPage(
                any(CurrentUser.class),
                eq(0),
                eq(10),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                isNull()
        );
    }

    @Test
    void shouldBindAuditLogFilterParameters() throws Exception {
        LocalDateTime startTime =
                LocalDateTime.of(2026, 12, 26, 0, 0);

        LocalDateTime endTime =
                LocalDateTime.of(2026, 12, 26, 23, 59);

        when(auditLogService.findPage(
                any(CurrentUser.class),
                eq(0),
                eq(20),
                eq(1L),
                eq("REVIEW.APPROVE"),
                eq(100L),
                isNull(),
                eq(startTime),
                eq(endTime)
        )).thenReturn(pageResponse());

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("page", "0")
                        .param("size", "20")
                        .param("operatorId", "1")
                        .param("action", "REVIEW.APPROVE")
                        .param("targetId", "100")
                        .param("startTime", "2026-12-26T00:00:00")
                        .param("endTime", "2026-12-26T23:59:00")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(auditLogService).findPage(
                any(CurrentUser.class),
                eq(0),
                eq(20),
                eq(1L),
                eq("REVIEW.APPROVE"),
                eq(100L),
                isNull(),
                eq(startTime),
                eq(endTime)
        );
    }

    @Test
    void shouldReturnUnauthorizedWhenNotAuthenticated()
            throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-logs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verifyNoInteractions(auditLogService);
    }

    @Test
    void publisherShouldNotAccessAuditLogs() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verifyNoInteractions(auditLogService);
    }
}