package com.risk.dshr.controller;

import com.risk.dshr.entity.enums.*;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.PublisherBatchClaimService;
import com.risk.dshr.service.PublisherService;
import com.risk.dshr.service.dto.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PublisherController.class)
@AutoConfigureMockMvc(addFilters = false)
class PublisherControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PublisherService publisherService;

    @MockitoBean
    private PublisherBatchClaimService publisherBatchClaimService;

    @BeforeEach
    void setUpSecurityContext() {
        CurrentUser currentUser =
                new CurrentUser(1L, "publisher-http-test", UserRole.PUBLISHER);

        var authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        currentUser,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_PUBLISHER"))
                );

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRegisterPlugin() throws Exception {
        when(publisherService.registerPlugin(
                any(),
                any(PublisherPluginCreateRequest.class)
        )).thenReturn(new PublisherPluginResponse(
                10L,
                "test-plugin",
                "author",
                "com.test.plugin",
                "https://example.com/repo",
                "https://example.com/repo",
                "test summary",
                "test description",
                PluginStatus.DRAFT,
                LocalDateTime.now(),
                LocalDateTime.now()
        ));

        mockMvc.perform(post("/api/v1/publisher/plugins")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "test-plugin",
                                  "authorPrefix": "author",
                                  "packageName": "com.test.plugin",
                                  "repoUrl": "https://example.com/repo",
                                  "repoUrlNorm": "https://example.com/repo",
                                  "summary": "test summary",
                                  "description": "test description"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(10))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }

    @Test
    void shouldQueryMyPlugins() throws Exception {
        when(publisherService.findMyPlugins(any()))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/publisher/plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void shouldRegisterPluginVersion() throws Exception {
        when(publisherService.registerPluginVersion(
                any(),
                eq(10L),
                any(PublisherPluginVersionCreateRequest.class)
        )).thenReturn(new PublisherPluginVersionResponse(
                100L,
                10L,
                "1.0.0",
                "1.0.0",
                "release notes",
                LocalDate.of(2026, 1, 1),
                "https://example.com/version",
                PluginVersionStatus.ACTIVE,
                LocalDateTime.now()
        ));

        mockMvc.perform(post("/api/v1/publisher/plugins/10/versions")
                        .contentType("application/json")
                        .content("""
                                {
                                  "version": "1.0.0",
                                  "packageVersion": "1.0.0",
                                  "releaseNotes": "release notes",
                                  "releaseDate": "2026-01-01",
                                  "sourceUrl": "https://example.com/version"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.pluginId").value(10));
    }

    @Test
    void shouldQueryPluginVersions() throws Exception {
        when(publisherService.findPluginVersions(any(), eq(10L)))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/publisher/plugins/10/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void shouldRegisterClaim() throws Exception {
        when(publisherService.registerClaim(
                any(),
                eq(100L),
                any(PublisherClaimCreateRequest.class)
        )).thenReturn(new PublisherClaimResponse(
                200L,
                100L,
                300L,
                ClaimSupportStatus.SUPPORTED,
                ClaimSourceType.MANUAL,
                "https://example.com/evidence",
                ClaimReviewStatus.PENDING,
                LocalDateTime.now()
        ));

        mockMvc.perform(post(
                        "/api/v1/publisher/plugin-versions/100/claims"
                )
                        .contentType("application/json")
                        .content("""
                                {
                                  "dshVersionId": 300,
                                  "supportStatus": "SUPPORTED",
                                  "sourceType": "MANUAL",
                                  "evidenceUrl": "https://example.com/evidence"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewStatus").value("PENDING"));
    }

    @Test
    void shouldRegisterDependency() throws Exception {
        when(publisherService.registerDependency(
                any(),
                eq(100L),
                any(PublisherDependencyCreateRequest.class)
        )).thenReturn(new PublisherDependencyResponse(
                400L,
                100L,
                "shared-module",
                ">=1.0.0",
                ">=1.0.0",
                DependencyParseStatus.PARSED,
                "1.0.0",
                DependencySourceType.MANUAL,
                null,
                LocalDateTime.now(),
                LocalDateTime.now()
        ));

        mockMvc.perform(post(
                        "/api/v1/publisher/plugin-versions/100/dependencies"
                )
                        .contentType("application/json")
                        .content("""
                                {
                                  "dependencyName": "shared-module",
                                  "rawConstraint": ">=1.0.0",
                                  "sourceType": "MANUAL"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dependencyName")
                        .value("shared-module"));
    }

    @Test
    void shouldRegisterRelation() throws Exception {
        when(publisherService.registerRelation(
                any(),
                any(PublisherRelationCreateRequest.class)
        )).thenReturn(new PublisherRelationResponse(
                500L,
                100L,
                101L,
                RelationType.CONFLICT,
                "conflict",
                null,
                RelationSource.MANUAL,
                RelationStatus.PENDING,
                LocalDateTime.now()
        ));

        mockMvc.perform(post("/api/v1/publisher/relations")
                        .contentType("application/json")
                        .content("""
                                {
                                  "pluginVersionAId": 100,
                                  "pluginVersionBId": 101,
                                  "relationType": "CONFLICT",
                                  "description": "conflict"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void shouldRejectInvalidPluginRequest() throws Exception {
        mockMvc.perform(post("/api/v1/publisher/plugins")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "",
                                  "repoUrl": "https://example.com/repo",
                                  "repoUrlNorm": "https://example.com/repo"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(publisherService);
    }
}