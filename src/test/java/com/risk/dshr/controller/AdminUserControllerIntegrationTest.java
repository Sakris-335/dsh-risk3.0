package com.risk.dshr.controller;

import com.risk.dshr.config.SecurityConfig;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.AdminUserService;
import com.risk.dshr.service.dto.AdminUserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminUserController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class AdminUserControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminUserService adminUserService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private SysUserRepository sysUserRepository;

    private CurrentUser admin() {
        return new CurrentUser(
                1L,
                "admin",
                UserRole.ADMIN
        );
    }

    private CurrentUser publisher() {
        return new CurrentUser(
                2L,
                "publisher",
                UserRole.PUBLISHER
        );
    }

    private RequestPostProcessor authenticatedAs(CurrentUser user) {
        var authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        user,
                        null,
                        List.of(
                                new SimpleGrantedAuthority(
                                        "ROLE_" + user.role().name()
                                )
                        )
                );

        return authentication(authentication);
    }

    private AdminUserResponse response() {
        LocalDateTime now = LocalDateTime.of(
                2026, 12, 26, 12, 0
        );

        return new AdminUserResponse(
                10L,
                "publisher",
                "Test Publisher",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE,
                now,
                now
        );
    }

    @Test
    void adminShouldFindUsers() throws Exception {
        when(adminUserService.findAll(any(CurrentUser.class)))
                .thenReturn(List.of(response()));

        mockMvc.perform(get("/api/v1/admin/users")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].id").value(10))
                .andExpect(jsonPath("$.data[0].username").value("publisher"))
                .andExpect(jsonPath("$.data[0].role").value("PUBLISHER"))
                .andExpect(jsonPath("$.data[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist());

        verify(adminUserService).findAll(any(CurrentUser.class));
    }

    @Test
    void adminShouldCreateUser() throws Exception {
        when(adminUserService.createUser(
                any(CurrentUser.class),
                any()
        )).thenReturn(response());

        String requestJson = """
                {
                    "username": "publisher",
                    "password": "StrongPassword!23",
                    "displayName": "Test Publisher",
                    "role": "PUBLISHER"
                }
                """;

        mockMvc.perform(post("/api/v1/admin/users")
                        .with(authenticatedAs(admin()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value("publisher"))
                .andExpect(jsonPath("$.data.role").value("PUBLISHER"));

        verify(adminUserService).createUser(
                any(CurrentUser.class),
                any()
        );
    }

    @Test
    void adminShouldResetPassword() throws Exception {
        when(adminUserService.resetPassword(
                any(CurrentUser.class),
                eq(10L),
                any()
        )).thenReturn(response());

        String requestJson = """
                {
                    "newPassword": "AnotherStrong!45"
                }
                """;

        mockMvc.perform(post(
                        "/api/v1/admin/users/10/reset-password"
                )
                        .with(authenticatedAs(admin()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value("publisher"));

        verify(adminUserService).resetPassword(
                any(CurrentUser.class),
                eq(10L),
                any()
        );
    }

    @Test
    void adminShouldUpdateUserStatus() throws Exception {
        when(adminUserService.updateStatus(
                any(CurrentUser.class),
                eq(10L),
                any()
        )).thenReturn(response());

        String requestJson = """
                {
                    "status": "DISABLED"
                }
                """;

        mockMvc.perform(patch("/api/v1/admin/users/10/status")
                        .with(authenticatedAs(admin()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(adminUserService).updateStatus(
                any(CurrentUser.class),
                eq(10L),
                any()
        );
    }

    @Test
    void shouldReturnUnauthorizedWhenNotAuthenticated()
            throws Exception {
        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        verifyNoInteractions(adminUserService);
    }

    @Test
    void publisherShouldNotManageUsers() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(adminUserService);
    }
}