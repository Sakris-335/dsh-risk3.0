package com.risk.dshr.controller;

import com.risk.dshr.common.ApiResponse;
import com.risk.dshr.security.AnonymousCheckRateLimiter;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.CombinationCompatibilityCheckService;
import com.risk.dshr.service.dto.CombinationCheckApiRequest;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/compatibility")
public class CombinationCheckController {

    private final CombinationCompatibilityCheckService
            combinationCompatibilityCheckService;

    private final ObjectProvider<AnonymousCheckRateLimiter>
            rateLimiterProvider;

    public CombinationCheckController(
            CombinationCompatibilityCheckService
                    combinationCompatibilityCheckService,
            ObjectProvider<AnonymousCheckRateLimiter>
                    rateLimiterProvider
    ) {
        this.combinationCompatibilityCheckService =
                combinationCompatibilityCheckService;
        this.rateLimiterProvider = rateLimiterProvider;
    }

    @PostMapping("/check")
    public ResponseEntity<ApiResponse<?>> check(

            @AuthenticationPrincipal CurrentUser currentUser,

            HttpServletRequest servletRequest,

            @Valid @RequestBody CombinationCheckApiRequest request
    ) {

        String authorization = servletRequest.getHeader(
                HttpHeaders.AUTHORIZATION
        );

        /*
         * 携带了 Authorization 但认证主体为空：
         * 说明凭证无效、过期、用户已禁用或会话版本已失效。
         *
         * 不能将这种请求降级为访客请求。
         */
        if (currentUser == null
                && authorization != null
                && !authorization.isBlank()) {

            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error(
                            401,
                            "登录凭证无效，请重新登录"
                    ));
        }

        if (currentUser != null) {

            /*
             * 登录用户保持原有保存历史行为。
             * 用户 ID 只取自服务端认证主体。
             */
            CombinationCheckRequest serviceRequest =
                    new CombinationCheckRequest(
                            currentUser.userId(),
                            request.dshVersionId(),
                            request.pluginVersionIds()
                    );

            CombinationCheckResponse result =
                    combinationCompatibilityCheckService.checkAndSave(
                            serviceRequest
                    );

            return ResponseEntity.ok(
                    ApiResponse.success(result)
            );
        }

        /*
         * 访客路径：服务端限流。
         *
         * 不读取 X-Forwarded-For，避免匿名请求伪造来源地址。
         */
        AnonymousCheckRateLimiter rateLimiter =
                rateLimiterProvider.getIfAvailable();

        /*
         * 正常应用启动时限流器应当存在。
         * 如果组件未装配，采取失败关闭策略。
         */
        if (rateLimiter == null) {
            return ResponseEntity
                    .status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.error(
                            503,
                            "匿名检查服务暂不可用"
                    ));
        }

        String clientIp = servletRequest.getRemoteAddr();

        if (!rateLimiter.isAllowed(clientIp)) {
            return ResponseEntity
                    .status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(ApiResponse.error(
                            429,
                            "匿名组合检查请求过于频繁，请稍后重试"
                    ));
        }

        /*
         * userId 明确为 null。
         * checkWithoutSave 不会保存历史或生成 recordId。
         */
        CombinationCheckRequest visitorRequest =
                new CombinationCheckRequest(
                        null,
                        request.dshVersionId(),
                        request.pluginVersionIds()
                );

        CombinationCheckResponse result =
                combinationCompatibilityCheckService.checkWithoutSave(
                        visitorRequest
                );

        return ResponseEntity.ok(
                ApiResponse.success(result)
        );
    }
}