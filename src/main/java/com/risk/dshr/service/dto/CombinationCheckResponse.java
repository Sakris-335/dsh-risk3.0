package com.risk.dshr.service.dto;

import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.FindingSeverity;
import com.risk.dshr.entity.enums.FindingType;
import com.risk.dshr.semver.service.CompatibilityCheckResult;

import java.util.List;

/**
 * 组合检查响应。
 *
 * algorithmStatus：
 * 表示纯版本约束算法的结果。
 *
 * hostCompatibility：
 * 表示插件与指定 DSH 宿主版本之间的兼容性声明结果。
 *
 * verdict：
 * 表示保存到历史记录中的综合结论。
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

    public enum HostCompatibility {
        SUPPORTED,
        UNSUPPORTED,
        UNKNOWN
    }

    public record Finding(
            FindingType findingType,
            String dependencyName,
            FindingSeverity severity,
            String message
    ) {
    }
}