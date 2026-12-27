package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.FindingSeverity;
import com.risk.dshr.entity.enums.FindingType;
import com.risk.dshr.semver.service.CompatibilityCheckResult;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 组合检查响应。
 *
 * recordId：
 * - 登录用户：保存后的检查历史 ID；
 * - 访客：null，表示本次检查没有生成历史记录。
 *
 * algorithmStatus：纯版本约束算法状态。
 * hostCompatibility：指定 DSH 宿主版本的兼容性状态。
 * verdict：综合检查结论。
 */
public record CombinationCheckResponse(

        Long recordId,

        CompatibilityCheckResult.Status algorithmStatus,

        HostCompatibility hostCompatibility,

        CheckVerdict verdict,

        String message,

        List<String> unknownReasons,

        List<Finding> findings,

        Long durationMs

) {

    public CombinationCheckResponse {
        unknownReasons = unknownReasons == null
                ? List.of()
                : List.copyOf(unknownReasons);

        findings = findings == null
                ? List.of()
                : List.copyOf(findings);
    }

    public enum HostCompatibility {
        SUPPORTED,
        UNSUPPORTED,
        UNKNOWN
    }

    /**
     * 单项发现。
     *
     * evidence 保存结构化证据：
     * CSP_UNSAT：pluginVersionId、moduleName、constraint
     * MANUAL_MUTEX：relationId、pluginVersionAId、pluginVersionBId、
     *               description、evidenceUrl
     * HOST_UNSUPPORTED：pluginVersionId、claimId、supportStatus 等
     * UNKNOWN：reason
     */
    public record Finding(
            FindingType findingType,
            String dependencyName,
            FindingSeverity severity,
            String message,
            Map<String, Object> evidence
    ) {

        /**
         * 兼容原有四参数构造调用。
         */
        public Finding(
                FindingType findingType,
                String dependencyName,
                FindingSeverity severity,
                String message
        ) {
            this(
                    findingType,
                    dependencyName,
                    severity,
                    message,
                    Map.of()
            );
        }

        public Finding {
            evidence = evidence == null
                    ? Map.of()
                    : Collections.unmodifiableMap(
                            new LinkedHashMap<>(evidence)
                    );
        }
    }
}