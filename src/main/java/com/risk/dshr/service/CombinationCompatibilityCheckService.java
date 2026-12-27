package com.risk.dshr.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import com.risk.dshr.entity.CheckRecord;
import com.risk.dshr.entity.CompatibilityClaim;
import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.ClaimSupportStatus;
import com.risk.dshr.entity.enums.FindingSeverity;
import com.risk.dshr.entity.enums.FindingType;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.semver.service.CompatibilityCheckRequest;
import com.risk.dshr.semver.service.CompatibilityCheckResult;
import com.risk.dshr.semver.service.CompatibilityCheckService;
import com.risk.dshr.semver.service.PluginSelection;
import com.risk.dshr.semver.solver.PluginConstraintIndex;
import com.risk.dshr.semver.solver.UnsatCoreExtractor;
import com.risk.dshr.service.dto.CombinationCheckRequest;
import com.risk.dshr.service.dto.CombinationCheckResponse;
import com.risk.dshr.service.dto.CombinationCheckResponse.Finding;
import com.risk.dshr.service.dto.CombinationCheckResponse.HostCompatibility;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CombinationCompatibilityCheckService {

    private static final String PARSER_VERSION = "1.0.0";

    private static final String ALGORITHM_VERSION = "1.0.0";

    private final SysUserRepository sysUserRepository;

    private final DshVersionRepository dshVersionRepository;

    private final PluginVersionRepository pluginVersionRepository;

    private final DependencyConstraintService dependencyConstraintService;

    private final CompatibilityClaimService compatibilityClaimService;

    /**
     * 仓库由 Spring 管理。
     *
     * 算法服务本身不注入，因为它需要使用每次请求动态生成的
     * PluginConstraintIndex。
     */
    private final CompatibilityRelationRepository compatibilityRelationRepository;

    private final CheckRecordService checkRecordService;

    private final ObjectMapper objectMapper;

    public CombinationCompatibilityCheckService(
            SysUserRepository sysUserRepository,
            DshVersionRepository dshVersionRepository,
            PluginVersionRepository pluginVersionRepository,
            DependencyConstraintService dependencyConstraintService,
            CompatibilityClaimService compatibilityClaimService,
            CompatibilityRelationRepository compatibilityRelationRepository,
            CheckRecordService checkRecordService,
            ObjectMapper objectMapper
    ) {
        this.sysUserRepository = sysUserRepository;
        this.dshVersionRepository = dshVersionRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dependencyConstraintService = dependencyConstraintService;
        this.compatibilityClaimService = compatibilityClaimService;
        this.compatibilityRelationRepository = compatibilityRelationRepository;
        this.checkRecordService = checkRecordService;
        this.objectMapper = objectMapper;
    }

    /**
     * 执行插件组合兼容性检查并保存历史记录。
     */
    @Transactional
    public CombinationCheckResponse checkAndSave(
            CombinationCheckRequest request
    ) {
        long startNanos = System.nanoTime();

        validateRequest(request);

        SysUser user = sysUserRepository.findById(request.userId())
                .orElseThrow(() ->
                        new IllegalArgumentException("用户不存在"));

        DshVersion dshVersion =
                dshVersionRepository.findById(request.dshVersionId())
                        .orElseThrow(() ->
                                new IllegalArgumentException("DSH 宿主版本不存在"));

        if (!isActive(dshVersion.getStatus())) {
            throw new IllegalArgumentException(
                    "当前 DSH 宿主版本未处于 ACTIVE 状态"
            );
        }

        List<Long> requestedIds = request.pluginVersionIds();

        List<PluginVersion> pluginVersions =
                pluginVersionRepository.findAllById(requestedIds);

        Map<Long, PluginVersion> pluginVersionMap =
                new HashMap<>();

        for (PluginVersion pluginVersion : pluginVersions) {
            pluginVersionMap.put(
                    pluginVersion.getId(),
                    pluginVersion
            );
        }

        if (pluginVersionMap.size() != requestedIds.size()) {
            Set<Long> missingIds = new LinkedHashSet<>(requestedIds);
            missingIds.removeAll(pluginVersionMap.keySet());

            throw new IllegalArgumentException(
                    "以下插件版本不存在：" + missingIds
            );
        }

        for (Long pluginVersionId : requestedIds) {
            PluginVersion pluginVersion =
                    pluginVersionMap.get(pluginVersionId);

            if (!isActive(pluginVersion.getStatus())) {
                throw new IllegalArgumentException(
                        "插件版本 " + pluginVersionId
                                + " 未处于 ACTIVE 状态"
                );
            }

            Plugin plugin = pluginVersion.getPlugin();

            if (plugin == null) {
                throw new IllegalArgumentException(
                        "插件版本 " + pluginVersionId
                                + " 未关联插件主体"
                );
            }

            if (plugin.getStatus() != PluginStatus.PUBLISHED) {
                throw new IllegalArgumentException(
                        "插件主体 " + plugin.getId()
                                + " 未处于 PUBLISHED 状态，不能参与正式组合检测"
                );
            }
        }

        Set<Long> selectedVersionIds =
                new LinkedHashSet<>(requestedIds);

        /*
         * 第一步：使用本次请求的插件版本 ID 构建约束索引。
         *
         * 这个 index 不能作为单例 Bean 注入，
         * 因为不同请求的插件选择不同。
         */
        PluginConstraintIndex constraintIndex =
                dependencyConstraintService.buildIndex(
                        selectedVersionIds
                );

        /*
         * 第二步：只收集依赖约束方面的未知原因。
         *
         * 这些原因会影响 CSP 算法状态。
         */
        List<String> dependencyUnknownReasons =
                new ArrayList<>(
                        dependencyConstraintService.findUnknownReasons(
                                selectedVersionIds
                        )
                );

        /*
         * 第三步：评估宿主兼容性。
         *
         * 宿主声明未知与依赖约束未知是两个不同维度。
         * 宿主未知不传入 CompatibilityCheckRequest。
         */
        List<CompatibilityClaim> claims =
                compatibilityClaimService.findClaimsByDshVersion(
                        dshVersion.getId()
                );

        HostEvaluation hostEvaluation =
                evaluateHostCompatibility(
                        requestedIds,
                        claims
                );

        /*
         * 第四步：创建本次请求专属的算法服务。
         *
         * 关键修复：
         * 1. 使用本次请求构建的 constraintIndex；
         * 2. 使用 Spring 注入的真实 relationRepository；
         * 3. 不要求 CompatibilityCheckService 注册为 Spring Bean。
         */
        PluginSelection selection =
                new PluginSelection(
                        requestedIds.stream()
                                .map(String::valueOf)
                                .toList()
                );

        CompatibilityCheckService algorithmService =
                new CompatibilityCheckService(
                        constraintIndex,
                        compatibilityRelationRepository
                );

        CompatibilityCheckResult algorithmResult =
                algorithmService.check(
                        new CompatibilityCheckRequest(
                                selection,
                                dependencyUnknownReasons
                        )
                );

        /*
         * 第五步：合并两类未知原因用于响应。
         *
         * 算法结果只反映 CSP 层面的状态；
         * response.unknownReasons 同时反映依赖和宿主未知信息。
         */
        Set<String> allUnknownReasons =
                new LinkedHashSet<>(dependencyUnknownReasons);

        allUnknownReasons.addAll(hostEvaluation.unknownReasons());

        if (algorithmResult.getUnknownReasons() != null) {
            allUnknownReasons.addAll(
                    algorithmResult.getUnknownReasons()
            );
        }

        List<String> responseUnknownReasons =
                new ArrayList<>(allUnknownReasons);

        /*
         * 第六步：整理算法发现和宿主发现。
         */
        List<Finding> findings = new ArrayList<>();

        List<CheckRecordService.FindingInput> findingInputs =
                new ArrayList<>();

        appendAlgorithmFindings(
                algorithmResult,
                findings,
                findingInputs
        );

        appendHostFindings(
                hostEvaluation,
                findings,
                findingInputs
        );

        /*
         * 第七步：计算综合历史结论。
         */
        CheckVerdict verdict = determineVerdict(
                algorithmResult,
                hostEvaluation.hostCompatibility()
        );

        long durationMs =
                (System.nanoTime() - startNanos) / 1_000_000L;

        /*
         * 第八步：构建快照。
         */
        String inputSnapshot = serialize(
                buildInputSnapshot(
                        request,
                        pluginVersions,
                        dshVersion
                )
        );

        String constraintSnapshot = serialize(
                buildConstraintSnapshot(
                        constraintIndex,
                        dependencyUnknownReasons,
                        hostEvaluation,
                        algorithmResult.getStatus().name()
                )
        );

        /*
         * 第九步：保存历史记录。
         */
        CheckRecord savedRecord =
                checkRecordService.saveCheckRecord(
                        new CheckRecordService.SaveCheckRecordRequest(
                                user.getId(),
                                dshVersion.getId(),
                                requestedIds,
                                verdict,
                                PARSER_VERSION,
                                ALGORITHM_VERSION,
                                inputSnapshot,
                                constraintSnapshot,
                                durationMs,
                                findingInputs
                        )
                );

        return new CombinationCheckResponse(
                savedRecord.getId(),
                algorithmResult.getStatus(),
                hostEvaluation.hostCompatibility(),
                verdict,
                buildResultMessage(
                        algorithmResult,
                        hostEvaluation.hostCompatibility()
                ),
                List.copyOf(responseUnknownReasons),
                List.copyOf(findings),
                durationMs
        );
    }

    private void validateRequest(
            CombinationCheckRequest request
    ) {
        if (request == null) {
            throw new IllegalArgumentException("检查请求不能为空");
        }

        if (request.userId() == null || request.userId() <= 0) {
            throw new IllegalArgumentException(
                    "用户 ID 不能为空且必须为正整数"
            );
        }

        if (request.dshVersionId() == null
                || request.dshVersionId() <= 0) {
            throw new IllegalArgumentException(
                    "DSH 宿主版本 ID 必须为正整数"
            );
        }

        if (request.pluginVersionIds() == null
                || request.pluginVersionIds().isEmpty()) {
            throw new IllegalArgumentException(
                    "至少需要选择一个插件版本"
            );
        }

        if (request.pluginVersionIds().size()
                > PluginSelection.MAX_PLUGIN_COUNT) {
            throw new IllegalArgumentException(
                    "一次最多选择 "
                            + PluginSelection.MAX_PLUGIN_COUNT
                            + " 个插件版本"
            );
        }

        Set<Long> uniqueIds =
                new LinkedHashSet<>(request.pluginVersionIds());

        if (uniqueIds.size() != request.pluginVersionIds().size()) {
            throw new IllegalArgumentException(
                    "插件版本 ID 不能重复"
            );
        }

        for (Long id : request.pluginVersionIds()) {
            if (id == null || id <= 0) {
                throw new IllegalArgumentException(
                        "插件版本 ID 必须为正整数"
                );
            }
        }
    }

    private boolean isActive(Enum<?> status) {
        return status != null
                && "ACTIVE".equals(status.name());
    }

    /**
     * 评估指定 DSH 版本下各插件版本的宿主兼容性声明。
     *
     * 只有 VERIFIED 声明可以参与判断。
     * 缺失、未审核、已拒绝声明均视为 UNKNOWN。
     */
    private HostEvaluation evaluateHostCompatibility(
            List<Long> selectedPluginVersionIds,
            List<CompatibilityClaim> claims
    ) {
        Map<Long, CompatibilityClaim> verifiedClaims =
                new HashMap<>();

        if (claims != null) {
            for (CompatibilityClaim claim : claims) {
                if (claim == null
                        || claim.getPluginVersion() == null
                        || claim.getPluginVersion().getId() == null) {
                    continue;
                }

                if (claim.getReviewStatus() == null
                        || !"VERIFIED".equals(
                                claim.getReviewStatus().name()
                        )) {
                    continue;
                }

                verifiedClaims.put(
                        claim.getPluginVersion().getId(),
                        claim
                );
            }
        }

        boolean hasUnsupported = false;
        boolean hasUnknown = false;

        List<HostFinding> hostFindings =
                new ArrayList<>();

        List<String> unknownReasons =
                new ArrayList<>();

        for (Long pluginVersionId : selectedPluginVersionIds) {

            CompatibilityClaim claim =
                    verifiedClaims.get(pluginVersionId);

            if (claim == null) {
                hasUnknown = true;

                String reason =
                        "插件版本 " + pluginVersionId
                                + " 在当前 DSH 宿主版本下"
                                + "没有已审核的兼容性声明";

                unknownReasons.add(reason);

                Map<String, Object> evidence =
                        new LinkedHashMap<>();

                evidence.put("pluginVersionId", pluginVersionId);
                evidence.put(
                        "reason",
                        "CLAIM_MISSING_OR_UNVERIFIED"
                );

                hostFindings.add(
                        new HostFinding(
                                FindingType.UNKNOWN,
                                null,
                                FindingSeverity.INFO,
                                reason,
                                evidence
                        )
                );

                continue;
            }

            ClaimSupportStatus supportStatus =
                    claim.getSupportStatus();

            if (supportStatus == ClaimSupportStatus.SUPPORTED) {
                continue;
            }

            if (supportStatus == ClaimSupportStatus.UNSUPPORTED) {
                hasUnsupported = true;

                String message =
                        "插件版本 " + pluginVersionId
                                + " 已审核声明不支持当前 DSH 宿主版本";

                Map<String, Object> evidence =
                        new LinkedHashMap<>();

                evidence.put(
                        "pluginVersionId",
                        pluginVersionId
                );
                evidence.put(
                        "claimId",
                        claim.getId()
                );
                evidence.put(
                        "supportStatus",
                        supportStatus.name()
                );
                evidence.put(
                        "reviewStatus",
                        claim.getReviewStatus().name()
                );
                evidence.put(
                        "sourceType",
                        claim.getSourceType() == null
                                ? null
                                : claim.getSourceType().name()
                );
                evidence.put(
                        "evidenceUrl",
                        claim.getEvidenceUrl()
                );

                hostFindings.add(
                        new HostFinding(
                                FindingType.HOST_UNSUPPORTED,
                                null,
                                FindingSeverity.HIGH,
                                message,
                                evidence
                        )
                );

                continue;
            }

            hasUnknown = true;

            String reason =
                    "插件版本 " + pluginVersionId
                            + " 的已审核兼容性声明为 UNKNOWN";

            unknownReasons.add(reason);

            Map<String, Object> evidence =
                    new LinkedHashMap<>();

            evidence.put("pluginVersionId", pluginVersionId);
            evidence.put(
                    "supportStatus",
                    supportStatus == null
                            ? "NULL"
                            : supportStatus.name()
            );

            hostFindings.add(
                    new HostFinding(
                            FindingType.UNKNOWN,
                            null,
                            FindingSeverity.INFO,
                            reason,
                            evidence
                    )
            );
        }

        HostCompatibility compatibility;

        if (hasUnsupported) {
            compatibility = HostCompatibility.UNSUPPORTED;
        } else if (hasUnknown) {
            compatibility = HostCompatibility.UNKNOWN;
        } else {
            compatibility = HostCompatibility.SUPPORTED;
        }

        return new HostEvaluation(
                compatibility,
                hostFindings,
                unknownReasons
        );
    }

    private void appendAlgorithmFindings(
            CompatibilityCheckResult result,
            List<Finding> responseFindings,
            List<CheckRecordService.FindingInput> recordFindings
    ) {
        /*
         * CSP UNSAT / MUS。
         */
        if (result.isUnsatisfiable()) {

            var coreEntries = result.getUnsatCoreEntries();

            if (coreEntries == null || coreEntries.isEmpty()) {

                addFinding(
                        FindingType.CSP_UNSAT,
                        null,
                        FindingSeverity.HIGH,
                        result.getMessage(),
                        Map.of("algorithmStatus", "UNSAT"),
                        responseFindings,
                        recordFindings
                );

            } else {
                for (UnsatCoreExtractor.ConstraintEntry entry
                        : coreEntries) {

                    Map<String, Object> evidence =
                            new LinkedHashMap<>();

                    evidence.put(
                            "pluginVersionId",
                            entry.getPluginId()
                    );
                    evidence.put(
                            "moduleName",
                            entry.getModuleName()
                    );
                    evidence.put(
                            "constraint",
                            entry.getConstraint() == null
                                    ? null
                                    : entry.getConstraint().toString()
                    );

                    addFinding(
                            FindingType.CSP_UNSAT,
                            entry.getModuleName(),
                            FindingSeverity.HIGH,
                            "版本约束不可满足：" + entry.getModuleName(),
                            evidence,
                            responseFindings,
                            recordFindings
                    );
                }
            }
        }

        /*
         * 人工互斥。
         */
        if (result.getManualConflictFindings() != null) {
            for (CompatibilityCheckResult.ManualConflictFinding manual
                    : result.getManualConflictFindings()) {

                Map<String, Object> evidence =
                        new LinkedHashMap<>();

                evidence.put(
                        "relationId",
                        manual.getRelationId()
                );
                evidence.put(
                        "pluginVersionAId",
                        manual.getPluginVersionAId()
                );
                evidence.put(
                        "pluginVersionBId",
                        manual.getPluginVersionBId()
                );
                evidence.put(
                        "description",
                        manual.getDescription()
                );
                evidence.put(
                        "evidenceUrl",
                        manual.getEvidenceUrl()
                );

                addFinding(
                        FindingType.MANUAL_MUTEX,
                        null,
                        FindingSeverity.HIGH,
                        manual.getDescription() == null
                                ? "发现已审核的人工互斥关系"
                                : manual.getDescription(),
                        evidence,
                        responseFindings,
                        recordFindings
                );
            }
        }

        /*
         * 算法层未知原因。
         *
         * 这里只会包含依赖约束层面的未知原因，
         * 不会包含宿主兼容性未知原因。
         */
        if (result.getUnknownReasons() != null) {
            for (String reason : result.getUnknownReasons()) {
                Map<String, Object> evidence =
                        new LinkedHashMap<>();

                evidence.put("reason", reason);

                addFinding(
                        FindingType.UNKNOWN,
                        null,
                        FindingSeverity.INFO,
                        reason,
                        evidence,
                        responseFindings,
                        recordFindings
                );
            }
        }
    }

    private void appendHostFindings(
            HostEvaluation hostEvaluation,
            List<Finding> responseFindings,
            List<CheckRecordService.FindingInput> recordFindings
    ) {
        for (HostFinding hostFinding : hostEvaluation.findings()) {
            addFinding(
                    hostFinding.findingType(),
                    hostFinding.dependencyName(),
                    hostFinding.severity(),
                    hostFinding.message(),
                    hostFinding.evidence(),
                    responseFindings,
                    recordFindings
            );
        }
    }

    private void addFinding(
            FindingType findingType,
            String dependencyName,
            FindingSeverity severity,
            String message,
            Map<String, Object> evidence,
            List<Finding> responseFindings,
            List<CheckRecordService.FindingInput> recordFindings
    ) {
        responseFindings.add(
                new Finding(
                        findingType,
                        dependencyName,
                        severity,
                        message,
                        evidence
                )
        );

        recordFindings.add(
                new CheckRecordService.FindingInput(
                        findingType,
                        dependencyName,
                        severity,
                        serialize(evidence),
                        message
                )
        );
    }

    /**
     * 历史记录综合结论映射。
     *
     * 宿主不支持不会伪装成 CSP UNSAT。
     */
    private CheckVerdict determineVerdict(
            CompatibilityCheckResult result,
            HostCompatibility hostCompatibility
    ) {
        if (result.isUnknown()) {
            return CheckVerdict.UNKNOWN;
        }

        if (result.isUnsatisfiable()) {
            return result.hasManualConflicts()
                    ? CheckVerdict.MIXED
                    : CheckVerdict.UNSAT;
        }

        if (result.hasManualConflicts()) {
            return CheckVerdict.MANUAL_MUTEX;
        }

        if (hostCompatibility != HostCompatibility.SUPPORTED) {
            return CheckVerdict.UNKNOWN;
        }

        return CheckVerdict.SAT;
    }

    private String buildResultMessage(
            CompatibilityCheckResult result,
            HostCompatibility hostCompatibility
    ) {
        return "算法判定：" + result.getStatus()
                + "；宿主兼容性：" + hostCompatibility
                + "；" + result.getMessage();
    }

    private Map<String, Object> buildInputSnapshot(
            CombinationCheckRequest request,
            List<PluginVersion> pluginVersions,
            DshVersion dshVersion
    ) {
        Map<String, Object> snapshot =
                new LinkedHashMap<>();

        snapshot.put("userId", request.userId());
        snapshot.put("dshVersionId", dshVersion.getId());
        snapshot.put("dshVersion", dshVersion.getVersion());
        snapshot.put(
                "pluginVersionIds",
                request.pluginVersionIds()
        );

        List<Map<String, Object>> plugins =
                new ArrayList<>();

        for (PluginVersion pluginVersion : pluginVersions) {
            Map<String, Object> item =
                    new LinkedHashMap<>();

            item.put("pluginVersionId", pluginVersion.getId());
            item.put("version", pluginVersion.getVersion());
            item.put(
                    "pluginId",
                    pluginVersion.getPlugin().getId()
            );
            item.put(
                    "pluginName",
                    pluginVersion.getPlugin().getName()
            );

            plugins.add(item);
        }

        snapshot.put("plugins", plugins);

        return snapshot;
    }

    private Map<String, Object> buildConstraintSnapshot(
            PluginConstraintIndex index,
            List<String> dependencyUnknownReasons,
            HostEvaluation hostEvaluation,
            String algorithmStatus
    ) {
        Map<String, Object> snapshot =
                new LinkedHashMap<>();

        snapshot.put("parserVersion", PARSER_VERSION);
        snapshot.put("algorithmVersion", ALGORITHM_VERSION);
        // 独立保存纯版本约束算法状态，不能从综合 verdict 反推。
        snapshot.put("algorithmStatus", algorithmStatus);

        List<Map<String, Object>> constraints =
                new ArrayList<>();

        for (UnsatCoreExtractor.ConstraintEntry entry
                : index.getEntries()) {

            Map<String, Object> item =
                    new LinkedHashMap<>();

            item.put("pluginVersionId", entry.getPluginId());
            item.put("moduleName", entry.getModuleName());
            item.put(
                    "constraint",
                    entry.getConstraint() == null
                            ? null
                            : entry.getConstraint().toString()
            );

            constraints.add(item);
        }

        snapshot.put("constraints", constraints);
        snapshot.put(
                "dependencyUnknownReasons",
                dependencyUnknownReasons
        );
        snapshot.put(
                "hostCompatibility",
                hostEvaluation.hostCompatibility().name()
        );

        List<Map<String, Object>> hostFindings =
                hostEvaluation.findings().stream()
                        .map(finding -> {
                            Map<String, Object> item =
                                    new LinkedHashMap<>();

                            item.put(
                                    "findingType",
                                    finding.findingType().name()
                            );
                            item.put(
                                    "message",
                                    finding.message()
                            );
                            item.put(
                                    "evidence",
                                    finding.evidence()
                            );

                            return item;
                        })
                        .collect(Collectors.toList());

        snapshot.put("hostFindings", hostFindings);

        return snapshot;
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "检查快照 JSON 序列化失败",
                    exception
            );
        }
    }

    private record HostEvaluation(
            HostCompatibility hostCompatibility,
            List<HostFinding> findings,
            List<String> unknownReasons
    ) {
    }

    private record HostFinding(
            FindingType findingType,
            String dependencyName,
            FindingSeverity severity,
            String message,
            Map<String, Object> evidence
    ) {
    }
}