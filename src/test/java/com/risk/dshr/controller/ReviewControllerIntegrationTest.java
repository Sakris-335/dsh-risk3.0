package com.risk.dshr.controller;

import com.risk.dshr.config.SecurityConfig;
import com.risk.dshr.dto.response.ReviewTaskResponse;
import com.risk.dshr.entity.enums.ReviewTargetType;
import com.risk.dshr.entity.enums.ReviewTaskStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.security.JwtService;
import com.risk.dshr.service.ReviewTaskService;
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

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReviewController.class)
@AutoConfigureMockMvc
@Import(SecurityConfig.class)
class ReviewControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReviewTaskService reviewTaskService;

    /*
     * 不 mock JwtAuthenticationFilter。
     * SecurityConfig 会创建真实过滤器，这里只替换过滤器依赖。
     *
     * 本测试使用 spring-security-test 的 authentication(...)
     * 注入认证对象，不发送 Bearer Token，因此 JwtService
     * 和 SysUserRepository 不需要配置 stub。
     */
    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private SysUserRepository sysUserRepository;

    private CurrentUser publisher() {
        return new CurrentUser(
                1L,
                "review-publisher",
                UserRole.PUBLISHER
        );
    }

    private CurrentUser admin() {
        return new CurrentUser(
                2L,
                "review-admin",
                UserRole.ADMIN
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

    private ReviewTaskResponse response(
            Long id,
            ReviewTargetType targetType,
            Long targetId,
            ReviewTaskStatus status,
            String comment
    ) {
        return new ReviewTaskResponse(
                id,
                targetType,
                targetId,
                1L,
                "review-publisher",
                status,
                comment,
                status == ReviewTaskStatus.PENDING ? null : 2L,
                status == ReviewTaskStatus.PENDING ? null : "review-admin",
                status == ReviewTaskStatus.PENDING
                        ? null
                        : LocalDateTime.of(2026, 12, 26, 10, 30),
                LocalDateTime.of(2026, 12, 26, 10, 0)
        );
    }

    @Test
    void shouldSubmitPluginForReview() throws Exception {
        when(reviewTaskService.submit(
                any(CurrentUser.class),
                eq(ReviewTargetType.PLUGIN),
                eq(10L)
        )).thenReturn(response(
                100L,
                ReviewTargetType.PLUGIN,
                10L,
                ReviewTaskStatus.PENDING,
                null
        ));

        mockMvc.perform(post("/api/v1/publisher/submit/PLUGIN/10")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.targetType").value("PLUGIN"))
                .andExpect(jsonPath("$.data.targetId").value(10))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        verify(reviewTaskService).submit(
                any(CurrentUser.class),
                eq(ReviewTargetType.PLUGIN),
                eq(10L)
        );
    }

    @Test
    void shouldSubmitClaimForReview() throws Exception {
        when(reviewTaskService.submit(
                any(CurrentUser.class),
                eq(ReviewTargetType.CLAIM),
                eq(20L)
        )).thenReturn(response(
                101L,
                ReviewTargetType.CLAIM,
                20L,
                ReviewTaskStatus.PENDING,
                null
        ));

        mockMvc.perform(post("/api/v1/publisher/submit/CLAIM/20")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.targetType").value("CLAIM"))
                .andExpect(jsonPath("$.data.targetId").value(20))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void shouldReturnOwnReviewTasksForPublisher() throws Exception {
        when(reviewTaskService.findMyTasks(any(CurrentUser.class)))
                .thenReturn(List.of(
                        response(
                                102L,
                                ReviewTargetType.PLUGIN,
                                12L,
                                ReviewTaskStatus.INSUFFICIENT,
                                "请补充插件说明"
                        )
                ));

        mockMvc.perform(get("/api/v1/publisher/reviews")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(102))
                .andExpect(jsonPath("$.data[0].targetType").value("PLUGIN"))
                .andExpect(jsonPath("$.data[0].targetId").value(12))
                .andExpect(jsonPath("$.data[0].status").value("INSUFFICIENT"))
                .andExpect(jsonPath("$.data[0].comment")
                        .value("请补充插件说明"));

        verify(reviewTaskService).findMyTasks(any(CurrentUser.class));
    }

    @Test
    void shouldReturnBadRequestForInvalidTargetType() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/publisher/submit/NOT_A_TARGET/30"
                ).with(authenticatedAs(publisher())))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(reviewTaskService);
    }

    @Test
    void shouldReturnPendingReviewTasksForAdmin() throws Exception {
        when(reviewTaskService.findPending(any(CurrentUser.class)))
                .thenReturn(List.of(
                        response(
                                100L,
                                ReviewTargetType.PLUGIN,
                                10L,
                                ReviewTaskStatus.PENDING,
                                null
                        ),
                        response(
                                101L,
                                ReviewTargetType.CLAIM,
                                20L,
                                ReviewTaskStatus.PENDING,
                                null
                        )
                ));

        mockMvc.perform(get("/api/v1/admin/reviews")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].targetType").value("PLUGIN"))
                .andExpect(jsonPath("$.data[1].targetType").value("CLAIM"));

        verify(reviewTaskService).findPending(any(CurrentUser.class));
    }

    @Test
    void shouldReturnReviewTaskDetailForAdmin() throws Exception {
        when(reviewTaskService.findById(any(CurrentUser.class), eq(100L)))
                .thenReturn(response(
                        100L,
                        ReviewTargetType.PLUGIN,
                        10L,
                        ReviewTaskStatus.PENDING,
                        null
                ));

        mockMvc.perform(get("/api/v1/admin/reviews/100")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.submitterId").value(1))
                .andExpect(jsonPath("$.data.submitterUsername")
                        .value("review-publisher"));
    }

    @Test
    void shouldApproveReviewTask() throws Exception {
        when(reviewTaskService.approve(
                any(CurrentUser.class),
                eq(100L),
                eq("审核通过")
        )).thenReturn(response(
                100L,
                ReviewTargetType.PLUGIN,
                10L,
                ReviewTaskStatus.APPROVED,
                "审核通过"
        ));

        mockMvc.perform(post("/api/v1/admin/reviews/100/approve")
                        .with(authenticatedAs(admin()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "comment": "审核通过"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.comment").value("审核通过"));

        verify(reviewTaskService).approve(
                any(CurrentUser.class),
                eq(100L),
                eq("审核通过")
        );
    }

    @Test
    void shouldRejectReviewTask() throws Exception {
        when(reviewTaskService.reject(
                any(CurrentUser.class),
                eq(100L),
                eq("证据不足")
        )).thenReturn(response(
                100L,
                ReviewTargetType.PLUGIN,
                10L,
                ReviewTaskStatus.REJECTED,
                "证据不足"
        ));

        mockMvc.perform(post("/api/v1/admin/reviews/100/reject")
                        .with(authenticatedAs(admin()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "comment": "证据不足"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.comment").value("证据不足"));
    }

    @Test
    void shouldAllowEmptyReviewComment() throws Exception {
        when(reviewTaskService.approve(
                any(CurrentUser.class),
                eq(100L),
                isNull()
        )).thenReturn(response(
                100L,
                ReviewTargetType.PLUGIN,
                10L,
                ReviewTaskStatus.APPROVED,
                null
        ));

        mockMvc.perform(post("/api/v1/admin/reviews/100/approve")
                        .with(authenticatedAs(admin()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(reviewTaskService).approve(
                any(CurrentUser.class),
                eq(100L),
                isNull()
        );
    }

    @Test
    void shouldRejectReviewCommentLongerThan2000Characters()
            throws Exception {
        String longComment = "a".repeat(2001);

        mockMvc.perform(post("/api/v1/admin/reviews/100/approve")
                        .with(authenticatedAs(admin()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "comment": "%s"
                                }
                                """.formatted(longComment)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(reviewTaskService);
    }

    @Test
    void shouldRevokeManualRelation() throws Exception {
        doNothing().when(reviewTaskService)
                .revokeRelation(any(CurrentUser.class), eq(500L));

        mockMvc.perform(post("/api/v1/admin/relations/500/revoke")
                        .with(authenticatedAs(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verify(reviewTaskService).revokeRelation(
                any(CurrentUser.class),
                eq(500L)
        );
    }

    @Test
    void shouldReturnUnauthorizedWhenNotAuthenticated()
            throws Exception {
        mockMvc.perform(get("/api/v1/admin/reviews"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verifyNoInteractions(reviewTaskService);
    }

    @Test
    void shouldReturnForbiddenWhenPublisherAccessesAdminEndpoint()
            throws Exception {
        mockMvc.perform(get("/api/v1/admin/reviews")
                        .with(authenticatedAs(publisher())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verifyNoInteractions(reviewTaskService);
    }
}