package com.risk.dshr.controller;

import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.exception.GlobalExceptionHandler;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import com.risk.dshr.service.CombinationCompatibilityCheckService;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CombinationCheckController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class CombinationCheckControllerIntegrationTest {

    private static final String CHECK_URL =
            "/api/v1/compatibility/check";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CombinationCompatibilityCheckService
            combinationCompatibilityCheckService;

    private RequestPostProcessor publisherAuthentication() {

        CurrentUser currentUser = new CurrentUser(
                10L,
                "publisher-test",
                UserRole.PUBLISHER
        );

        var authentication =
                new UsernamePasswordAuthenticationToken(
                        currentUser,
                        null,
                        List.of(
                                new SimpleGrantedAuthority("ROLE_PUBLISHER")
                        )
                );

        return request -> {
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            return request;
        };
    }

    @Test
    void shouldReturnSuccessWhenRequestIsValid() throws Exception {

        CombinationCheckResponse response =
                new CombinationCheckResponse(
                        1001L,
                        CompatibilityCheckResult.Status.SAT,
                        CombinationCheckResponse.HostCompatibility.SUPPORTED,
                        CheckVerdict.SAT,
                        "组合兼容性检查完成",
                        List.of(),
                        List.of(),
                        12L
                );

        when(combinationCompatibilityCheckService.checkAndSave(
                any(CombinationCheckRequest.class)
        )).thenReturn(response);

        String requestJson = """
                {
                    "dshVersionId": 1,
                    "pluginVersionIds": [1, 2]
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.recordId").value(1001))
                .andExpect(jsonPath("$.data.algorithmStatus").value("SAT"))
                .andExpect(jsonPath("$.data.hostCompatibility")
                        .value("SUPPORTED"))
                .andExpect(jsonPath("$.data.verdict").value("SAT"))
                .andExpect(jsonPath("$.data.unknownReasons").isArray())
                .andExpect(jsonPath("$.data.findings").isArray())
                .andExpect(jsonPath("$.data.durationMs").value(12));

        verify(combinationCompatibilityCheckService)
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldUseAuthenticatedUserIdInsteadOfClientUserId()
            throws Exception {

        CombinationCheckResponse response =
                new CombinationCheckResponse(
                        1002L,
                        CompatibilityCheckResult.Status.SAT,
                        CombinationCheckResponse.HostCompatibility.SUPPORTED,
                        CheckVerdict.SAT,
                        "组合兼容性检查完成",
                        List.of(),
                        List.of(),
                        10L
                );

        when(combinationCompatibilityCheckService.checkAndSave(
                any(CombinationCheckRequest.class)
        )).thenReturn(response);

        String requestJson = """
                {
                    "userId": 999,
                    "dshVersionId": 1,
                    "pluginVersionIds": [1]
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<CombinationCheckRequest> captor =
                org.mockito.ArgumentCaptor.forClass(
                        CombinationCheckRequest.class
                );

        verify(combinationCompatibilityCheckService)
                .checkAndSave(captor.capture());

        org.junit.jupiter.api.Assertions.assertEquals(
                10L,
                captor.getValue().userId()
        );
    }

    @Test
    void shouldReturnBadRequestWhenDshVersionIdIsMissing()
            throws Exception {

        String requestJson = """
                {
                    "pluginVersionIds": [1, 2]
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message")
                        .value("dshVersionId 不能为空"));

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldReturnBadRequestWhenPluginVersionIdsIsMissing()
            throws Exception {

        String requestJson = """
                {
                    "dshVersionId": 1
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldReturnBadRequestWhenPluginVersionIdsIsEmpty()
            throws Exception {

        String requestJson = """
                {
                    "dshVersionId": 1,
                    "pluginVersionIds": []
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldReturnBadRequestWhenPluginVersionIdsExceedLimit()
            throws Exception {

        String requestJson = """
                {
                    "dshVersionId": 1,
                    "pluginVersionIds": [
                        1, 2, 3, 4, 5,
                        6, 7, 8, 9, 10,
                        11, 12, 13, 14, 15,
                        16, 17, 18, 19, 20, 21
                    ]
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message")
                        .value("插件版本数量必须在 1 到 20 之间"));

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldReturnBadRequestWhenPluginVersionIdsAreDuplicated()
            throws Exception {

        String requestJson = """
                {
                    "dshVersionId": 1,
                    "pluginVersionIds": [1, 2, 1]
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message")
                        .value("pluginVersionIds 中不能包含重复的 ID"));

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldHandleBusinessValidationException() throws Exception {

        when(combinationCompatibilityCheckService.checkAndSave(
                any(CombinationCheckRequest.class)
        )).thenThrow(new IllegalArgumentException("用户不存在"));

        String requestJson = """
                {
                    "dshVersionId": 1,
                    "pluginVersionIds": [1]
                }
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("用户不存在"));
    }

    @Test
    void shouldReturnBadRequestWhenJsonIsMalformed() throws Exception {

        String requestJson = """
                {
                    "dshVersionId":
                """;

        mockMvc.perform(post(CHECK_URL)
                        .with(publisherAuthentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}