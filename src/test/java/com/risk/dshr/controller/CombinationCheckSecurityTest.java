package com.risk.dshr.controller;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.exception.GlobalExceptionHandler;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.CombinationCompatibilityCheckService;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import com.risk.dshr.entity.enums.CheckVerdict;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CombinationCheckController.class)
@Import({
        com.risk.dshr.config.SecurityConfig.class,
        GlobalExceptionHandler.class
})
class CombinationCheckSecurityTest {

    private static final String CHECK_URL =
            "/api/v1/compatibility/check";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CombinationCompatibilityCheckService
            combinationCompatibilityCheckService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private SysUserRepository sysUserRepository;

    private String requestJson() {
        return """
                {
                    "dshVersionId": 1,
                    "pluginVersionIds": [1]
                }
                """;
    }

    private SysUser createPublisher() {

        SysUser user = new SysUser(
                "publisher-test",
                "unused",
                "测试发布者",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        ReflectionTestUtils.setField(user, "id", 10L);

        return user;
    }

    private CombinationCheckResponse successResponse() {

        return new CombinationCheckResponse(
                1001L,
                CompatibilityCheckResult.Status.SAT,
                CombinationCheckResponse.HostCompatibility.SUPPORTED,
                CheckVerdict.SAT,
                "组合兼容性检查完成",
                List.of(),
                List.of(),
                10L
        );
    }

    @Test
    void shouldRejectVisitorWithoutToken() throws Exception {

        mockMvc.perform(post(CHECK_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldAllowPublisherWithValidToken() throws Exception {

        when(jwtService.parseToken("valid-test-token"))
                .thenReturn(
                        new JwtService.TokenClaims(
                                10L,
                                "publisher-test",
                                0L
                        )
                );

        when(sysUserRepository.findById(10L))
                .thenReturn(Optional.of(createPublisher()));

        when(combinationCompatibilityCheckService.checkAndSave(
                any(CombinationCheckRequest.class)
        )).thenReturn(successResponse());

        mockMvc.perform(post(CHECK_URL)
                        .header(
                                "Authorization",
                                "Bearer valid-test-token"
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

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
    void shouldRejectDisabledUserEvenWhenTokenIsValid()
            throws Exception {

        SysUser disabledUser = createPublisher();
        disabledUser.setStatus(UserStatus.DISABLED);

        when(jwtService.parseToken("valid-test-token"))
                .thenReturn(
                        new JwtService.TokenClaims(
                                10L,
                                "publisher-test",
                                0L
                        )
                );

        when(sysUserRepository.findById(10L))
                .thenReturn(Optional.of(disabledUser));

        mockMvc.perform(post(CHECK_URL)
                        .header(
                                "Authorization",
                                "Bearer valid-test-token"
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }

    @Test
    void shouldRejectTokenWhenUserDoesNotExist()
            throws Exception {

        when(jwtService.parseToken("valid-test-token"))
                .thenReturn(
                        new JwtService.TokenClaims(
                                999L,
                                "missing-user",
                                0L
                        )
                );

        when(sysUserRepository.findById(999L))
                .thenReturn(Optional.empty());

        mockMvc.perform(post(CHECK_URL)
                        .header(
                                "Authorization",
                                "Bearer valid-test-token"
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isUnauthorized());

        verify(combinationCompatibilityCheckService, never())
                .checkAndSave(any(CombinationCheckRequest.class));
    }
}