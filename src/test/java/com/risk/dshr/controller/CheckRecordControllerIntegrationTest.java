package com.risk.dshr.controller;

import com.risk.dshr.exception.GlobalExceptionHandler;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.CheckRecordQueryService;
import com.risk.dshr.service.dto.CheckRecordDetailResponse;
import com.risk.dshr.service.dto.CheckRecordPageResponse;
import com.risk.dshr.service.dto.CheckRecordSummary;
import com.risk.dshr.entity.enums.UserRole;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CheckRecordControllerIntegrationTest {

    private CheckRecordQueryService queryService;
    private MockMvc mockMvc;

    private final CurrentUser publisher =
            new CurrentUser(10L, "publisher-test", UserRole.PUBLISHER);

    private final CurrentUser admin =
            new CurrentUser(99L, "admin-test", UserRole.ADMIN);

    @BeforeEach
    void setUp() {
        queryService = mock(CheckRecordQueryService.class);

        CheckRecordController controller =
                new CheckRecordController(queryService);

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setCustomArgumentResolvers(
                        new AuthenticationPrincipalArgumentResolver()
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publisherShouldGetOwnHistoryWithDefaultPageParameters()
            throws Exception {
        setAuthenticatedUser(publisher);

        CheckRecordPageResponse page = new CheckRecordPageResponse(
                0,
                10,
                1,
                1,
                true,
                true,
                List.of(new CheckRecordSummary(
                        100L,
                        "1.0.0",
                        2,
                        null,
                        "test-algorithm",
                        15L,
                        null
                ))
        );

        when(queryService.findPage(publisher, 0, 10))
                .thenReturn(page);

        mockMvc.perform(get("/api/v1/check-records")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].recordId").value(100))
                .andExpect(jsonPath("$.data.content[0].dshVersion")
                        .value("1.0.0"));

        verify(queryService).findPage(publisher, 0, 10);
    }

    @Test
    void shouldPassCustomPageParametersToService() throws Exception {
        setAuthenticatedUser(publisher);

        when(queryService.findPage(publisher, 2, 20))
                .thenReturn(new CheckRecordPageResponse(
                        2, 20, 0, 0, false, true, List.of()
                ));

        mockMvc.perform(get("/api/v1/check-records")
                        .param("page", "2")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.size").value(20));

        verify(queryService).findPage(publisher, 2, 20);
    }

    @Test
    void adminShouldBePassedToHistoryService() throws Exception {
        setAuthenticatedUser(admin);

        when(queryService.findPage(admin, 0, 10))
                .thenReturn(new CheckRecordPageResponse(
                        0, 10, 0, 0, true, true, List.of()
                ));

        mockMvc.perform(get("/api/v1/check-records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(queryService).findPage(admin, 0, 10);
    }

    @Test
    void shouldReturnRecordDetail() throws Exception {
        setAuthenticatedUser(publisher);

        CheckRecordDetailResponse detail =
                new CheckRecordDetailResponse(
                        100L,
                        "1.0.0",
                        1,
                        null,
                        "test-parser",
                        "test-algorithm",
                        "{\"plugins\":[1]}",
                        "{\"constraints\":[]}",
                        15L,
                        null,
                        List.of(new CheckRecordDetailResponse.PluginItem(
                                200L,
                                "test-plugin",
                                "1.0.0",
                                "1.0.0"
                        )),
                        List.of()
                );

        when(queryService.findDetail(publisher, 100L))
                .thenReturn(detail);

        mockMvc.perform(get("/api/v1/check-records/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.recordId").value(100))
                .andExpect(jsonPath("$.data.dshVersion").value("1.0.0"))
                .andExpect(jsonPath("$.data.items[0].pluginName")
                        .value("test-plugin"));

        verify(queryService).findDetail(publisher, 100L);
    }

    @Test
    void shouldReturn404WhenRecordDoesNotExistOrIsNotOwned()
            throws Exception {
        setAuthenticatedUser(publisher);

        when(queryService.findDetail(publisher, 999L))
                .thenThrow(new EntityNotFoundException("未找到该检查记录"));

        mockMvc.perform(get("/api/v1/check-records/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("未找到该检查记录"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void shouldReturn400WhenPageParameterIsNotAnInteger()
            throws Exception {
        setAuthenticatedUser(publisher);

        mockMvc.perform(get("/api/v1/check-records")
                        .param("page", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn400WhenServiceRejectsPageParameters()
            throws Exception {
        setAuthenticatedUser(publisher);

        when(queryService.findPage(publisher, -1, 10))
                .thenThrow(new IllegalArgumentException(
                        "page 不能小于 0"
                ));

        mockMvc.perform(get("/api/v1/check-records")
                        .param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message")
                        .value("page 不能小于 0"));
    }

    private void setAuthenticatedUser(CurrentUser currentUser) {
        var authentication =
                new UsernamePasswordAuthenticationToken(
                        currentUser,
                        null,
                        List.of()
                );

        var context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }
}
