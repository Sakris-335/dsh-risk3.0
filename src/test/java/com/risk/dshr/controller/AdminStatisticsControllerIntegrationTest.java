package com.risk.dshr.controller;

import com.risk.dshr.config.SecurityConfig;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.AdminStatisticsService;
import com.risk.dshr.service.dto.AdminStatisticsResponse;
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

import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AdminStatisticsController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class AdminStatisticsControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminStatisticsService adminStatisticsService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private SysUserRepository sysUserRepository;

    private CurrentUser admin() {
        return new CurrentUser(
                1L,
                "statistics-admin",
                UserRole.ADMIN
        );
    }

    private CurrentUser publisher() {
        return new CurrentUser(
                2L,
                "statistics-publisher",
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

    private AdminStatisticsResponse response() {
        return new AdminStatisticsResponse(
                100L,
                60L,
                80L,
                5L,
                30L,
                12L,
                500L
        );
    }

    @Test
    void adminShouldGetStatisticsOverview() throws Exception {
        when(adminStatisticsService.getOverview(any(CurrentUser.class)))
                .thenReturn(response());

        mockMvc.perform(get("/api/v1/admin/statistics/overview")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.totalPlugins").value(100))
                .andExpect(jsonPath("$.data.publishedPlugins").value(60))
                .andExpect(jsonPath("$.data.activePluginVersions").value(80))
                .andExpect(jsonPath("$.data.pendingReviewTasks").value(5))
                .andExpect(jsonPath(
                        "$.data.verifiedCompatibilityClaims"
                ).value(30))
                .andExpect(jsonPath(
                        "$.data.effectiveManualRelations"
                ).value(12))
                .andExpect(jsonPath("$.data.totalCheckRecords").value(500));

        verify(adminStatisticsService).getOverview(any(CurrentUser.class));
    }

    @Test
    void shouldReturnUnauthorizedWhenNotAuthenticated()
            throws Exception {
        mockMvc.perform(get("/api/v1/admin/statistics/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verifyNoInteractions(adminStatisticsService);
    }

    @Test
    void publisherShouldNotAccessStatistics() throws Exception {
        mockMvc.perform(get("/api/v1/admin/statistics/overview")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verifyNoInteractions(adminStatisticsService);
    }
}
