package com.risk.dshr.controller;

import com.risk.dshr.config.SecurityConfig;
import com.risk.dshr.entity.enums.ImportBatchStatus;
import com.risk.dshr.entity.enums.ImportDetailStatus;
import com.risk.dshr.entity.enums.ImportFileFormat;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.MetadataImportQueryService;
import com.risk.dshr.service.dto.MetadataImportBatchResponse;
import com.risk.dshr.service.dto.MetadataImportDetailResponse;
import com.risk.dshr.service.dto.PageResponse;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MetadataImportQueryController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class MetadataImportQueryControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MetadataImportQueryService queryService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private SysUserRepository sysUserRepository;

    private CurrentUser admin() {
        return new CurrentUser(
                2L,
                "import-admin",
                UserRole.ADMIN
        );
    }

    private CurrentUser publisher() {
        return new CurrentUser(
                1L,
                "import-publisher",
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

    private MetadataImportBatchResponse batchResponse() {
        return new MetadataImportBatchResponse(
                7L,
                "plugins.json",
                ImportFileFormat.JSON,
                "a".repeat(64),
                "dataset-2026",
                ImportBatchStatus.PARTIAL,
                3,
                1,
                1,
                1,
                99L,
                "system-metadata-import",
                LocalDateTime.of(2026, 12, 27, 10, 0),
                LocalDateTime.of(2026, 12, 27, 10, 1)
        );
    }

    @Test
    void shouldReturnPagedImportBatchesForAdmin() throws Exception {
        when(queryService.findBatches(
                any(CurrentUser.class),
                isNull(),
                eq(0),
                eq(20)
        )).thenReturn(
                new PageResponse<>(
                        0,
                        20,
                        1,
                        1,
                        true,
                        true,
                        List.of(batchResponse())
                )
        );

        mockMvc.perform(get("/api/v1/admin/metadata-imports")
                        .param("page", "0")
                        .param("size", "20")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].batchId").value(7))
                .andExpect(jsonPath("$.data.content[0].status")
                        .value("PARTIAL"))
                .andExpect(jsonPath("$.data.content[0].fileSha256")
                        .value("a".repeat(64)));

        verify(queryService).findBatches(
                any(CurrentUser.class),
                isNull(),
                eq(0),
                eq(20)
        );
    }

    @Test
    void shouldRejectPublisherAccessToImportHistory() throws Exception {
        mockMvc.perform(get("/api/v1/admin/metadata-imports")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isForbidden());

        verifyNoInteractions(queryService);
    }

    @Test
    void shouldReturnPagedFailedDetailsForAdmin() throws Exception {
        MetadataImportDetailResponse detail =
                new MetadataImportDetailResponse(
                        71L,
                        7L,
                        null,
                        "https://example.com/plugins/demo|demo",
                        "demo-plugin",
                        2,
                        ImportDetailStatus.FAILED,
                        "IMPORT_GROUP_WRITE_FAILED",
                        "plugins[1].versions[0]",
                        "版本数据写入失败",
                        LocalDateTime.of(2026, 12, 27, 10, 0, 30)
                );

        when(queryService.findDetails(
                any(CurrentUser.class),
                eq(7L),
                eq(ImportDetailStatus.FAILED),
                eq(1),
                eq(5)
        )).thenReturn(
                new PageResponse<>(
                        1,
                        5,
                        6,
                        2,
                        false,
                        true,
                        List.of(detail)
                )
        );

        mockMvc.perform(get(
                        "/api/v1/admin/metadata-imports/7/details"
                )
                        .param("page", "1")
                        .param("size", "5")
                        .param("status", "FAILED")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.totalElements").value(6))
                .andExpect(jsonPath("$.data.content[0].detailId").value(71))
                .andExpect(jsonPath("$.data.content[0].status")
                        .value("FAILED"))
                .andExpect(jsonPath("$.data.content[0].errorCode")
                        .value("IMPORT_GROUP_WRITE_FAILED"))
                .andExpect(jsonPath("$.data.content[0].fieldPath")
                        .value("plugins[1].versions[0]"));

        verify(queryService).findDetails(
                any(CurrentUser.class),
                eq(7L),
                eq(ImportDetailStatus.FAILED),
                eq(1),
                eq(5)
        );
    }

    @Test
    void shouldDownloadCsvErrorDetailsWithSafeFilename() throws Exception {
        byte[] csv = (
                "\uFEFFdetailId,pluginName,errorCode\r\n"
                        + "71,demo-plugin,IMPORT_GROUP_WRITE_FAILED\r\n"
        ).getBytes(StandardCharsets.UTF_8);

        when(queryService.exportErrors(
                any(CurrentUser.class),
                eq(7L),
                eq("csv")
        )).thenReturn(csv);

        mockMvc.perform(get(
                        "/api/v1/admin/metadata-imports/7/errors/export"
                )
                        .param("format", "csv")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        new MediaType("text", "csv")
                ))
                .andExpect(header().string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString(
                                "metadata-import-7-errors.csv"
                        )
                ))
                .andExpect(content().bytes(csv));

        verify(queryService).exportErrors(
                any(CurrentUser.class),
                eq(7L),
                eq("csv")
        );
    }
}
