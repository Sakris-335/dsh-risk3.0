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
     * 登录用户检查入口：执行计算并保存完整检查历史。
     */
    @Transactional
    public CombinationCheckResponse checkAndSave(
            CombinationCheckRequest request
    ) {
        validateRequest(request, true);

        return executeCheck(request, true);
    }

    /**
     * 访客检查入口：执行相同计算，但不保存历史。
     *
     * 为避免调用方误用，此入口拒绝任何非空 userId。
     */
    @Transactional(readOnly = true)
    public CombinationCheckResponse checkWithoutSave(
            CombinationCheckRequest request
    ) {
        validateRequest(request, false);

        return executeCheck(request, false);
    }

    /**
     * 两种身份共用的唯一计算流程。
     *
     * persist=true：登录用户，保存快照和历史。
     * persist=false：访客，只返回当前计算结果。
     */
    private CombinationCheckResponse executeCheck(
            CombinationCheckRequest request,
            boolean persist
    ) {
        long startNanos = System.nanoTime();

        SysUser user = null;

        if (persist) {
            user = sysUserRepository.findById(request.userId())
                    .orElseThrow(() ->
                            new IllegalArgumentException("用户不存在"));
        }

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

        /*
         * 保持原有正式检测准入规则：
         * 1. 插件版本必须 ACTIVE；
         * 2. 必须关联插件主体；
         * 3. 插件主体必须 PUBLISHED。
         */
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
         * 第一步：构建本次请求专属的约束索引。
         */
        PluginConstraintIndex constraintIndex =
                dependencyConstraintService.buildIndex(
                        selectedVersionIds
                );

        /*
         * 第二步：收集依赖约束方面的未知原因。
         */
        List<String> dependencyUnknownReasons =
                new ArrayList<>(
                        dependencyConstraintService.findUnknownReasons(
                                selectedVersionIds
                        )
                );

        /*
         * 第三步：评估宿主兼容性。
         * 只有 VERIFIED 声明参与判断。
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
         * 第四步：执行组合约束算法。
         * 算法服务使用本次请求的 constraintIndex 和真实关系仓库。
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
         * 第五步：合并未知原因。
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
         *
         * findingInputs 仅用于登录用户保存记录。
         * 访客计算时只在内存中构建，不会持久化。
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
         * 第七步：计算综合结论。
         */
        CheckVerdict verdict = determineVerdict(
                algorithmResult,
                hostEvaluation.hostCompatibility()
        );

        long durationMs =
                (System.nanoTime() - startNanos) / 1_000_000L;

        /*
         * 第八、九步：只有登录用户生成快照并保存历史。
         *
         * 访客路径不会调用 CheckRecordService，
         * 不会生成 CheckRecord，也不会获得 recordId。
         */
        CheckRecord savedRecord = null;

        if (persist) {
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

            savedRecord =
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
        }

        return new CombinationCheckResponse(
                savedRecord == null ? null : savedRecord.getId(),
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
            CombinationCheckRequest request,
            boolean persist
    ) {
        if (request == null) {
            throw new IllegalArgumentException("检查请求不能为空");
        }

        if (persist) {
            if (request.userId() == null || request.userId() <= 0) {
                throw new IllegalArgumentException(
                        "登录用户 ID 不能为空且必须为正整数"
                );
            }
        } else if (request.userId() != null) {
            throw new IllegalArgumentException(
                    "访客检查不能指定用户 ID"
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