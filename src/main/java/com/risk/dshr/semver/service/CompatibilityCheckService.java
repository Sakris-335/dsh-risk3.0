package com.risk.dshr.semver.service;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.semver.solver.ConstraintSolver;
import com.risk.dshr.semver.solver.PluginConstraintIndex;
import com.risk.dshr.semver.solver.UnsatCoreExtractor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 插件组合兼容性检测业务服务。
 *
 * 依赖约束求解与人工互斥关系检查彼此独立。
 */
public class CompatibilityCheckService {

    private final PluginConstraintIndex constraintIndex;

    /**
     * 可选的人工关系查询仓库。
     * 为空时保持原有纯算法检查行为。
     */
    private final CompatibilityRelationRepository relationRepository;

    /**
     * 原有构造器，保持算法层测试和调用兼容。
     */
    public CompatibilityCheckService(
            PluginConstraintIndex constraintIndex
    ) {
        this(constraintIndex, null);
    }

    /**
     * 接入数据库人工关系查询的构造器。
     */
    public CompatibilityCheckService(
            PluginConstraintIndex constraintIndex,
            CompatibilityRelationRepository relationRepository
    ) {
        if (constraintIndex == null) {
            throw new IllegalArgumentException(
                    "Plugin constraint index must not be null."
            );
        }

        this.constraintIndex = constraintIndex;
        this.relationRepository = relationRepository;
    }

    public CompatibilityCheckResult check(
            CompatibilityCheckRequest request
    ) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "Compatibility check request must not be null."
            );
        }

        PluginSelection selection = request.getPluginSelection();
        List<String> selectedPluginIds = selection.getPluginIds();

        List<String> unknownReasons =
                new ArrayList<>(request.getUnknownReasons());

        /*
         * 先独立查询已审核人工互斥关系。
         * 即使依赖元数据不完整，也保留已经确认的关系发现。
         */
        List<CompatibilityCheckResult.ManualConflictFinding> findings =
                findManualConflictFindings(selectedPluginIds, unknownReasons);

        if (!unknownReasons.isEmpty()) {
            return CompatibilityCheckResult.unknown(
                    selectedPluginIds,
                    unknownReasons,
                    findings
            );
        }

        Set<String> selectedPluginIdSet =
                selection.getPluginIdSet();

        ConstraintSolver.SolveResult solveResult =
                constraintIndex.solve(selectedPluginIdSet);

        if (solveResult.isSatisfiable()) {
            return CompatibilityCheckResult.sat(
                    selectedPluginIds,
                    findings
            );
        }

        UnsatCoreExtractor.UnsatCore unsatCore =
                constraintIndex.extractUnsatCore(
                        selectedPluginIdSet
                );

        List<UnsatCoreExtractor.ConstraintEntry> coreEntries =
                new ArrayList<>(unsatCore.getEntries());

        Set<String> pluginIds = new LinkedHashSet<>(
                unsatCore.getPluginIds()
        );

        Set<String> moduleNames = new LinkedHashSet<>(
                unsatCore.getModuleNames()
        );

        return CompatibilityCheckResult.unsat(
                selectedPluginIds,
                coreEntries,
                new ArrayList<>(pluginIds),
                new ArrayList<>(moduleNames),
                findings
        );
    }

    /**
     * 查询本次选择中命中的已审核人工 CONFLICT 关系。
     *
     * REQUIRES 不在本方法中处理。
     */
    private List<CompatibilityCheckResult.ManualConflictFinding>
    findManualConflictFindings(
            List<String> selectedPluginIds,
            List<String> unknownReasons
    ) {
        if (relationRepository == null || selectedPluginIds.size() < 2) {
            return List.of();
        }

        Set<Long> selectedIds = new LinkedHashSet<>();

        for (String pluginId : selectedPluginIds) {
            try {
                selectedIds.add(Long.parseLong(pluginId));
            } catch (NumberFormatException exception) {
                unknownReasons.add(
                        "Plugin version ID is not a valid numeric database ID: "
                                + pluginId
                );
                return List.of();
            }
        }

        List<CompatibilityRelation> relations =
                relationRepository.findManualRelationsAmongSelectedVersions(
                        RelationStatus.VERIFIED,
                        RelationType.CONFLICT,
                        selectedIds
                );

        if (relations == null || relations.isEmpty()) {
            return List.of();
        }

        return relations.stream()
                .filter(relation ->
                        relation.getSource() != null
                                && relation.getSource().name().equals("MANUAL")
                )
                .filter(relation ->
                        relation.getStatus() == RelationStatus.VERIFIED
                                && relation.getRelationType() == RelationType.CONFLICT
                )
                .filter(relation -> {
                    Long a = relation.getPluginVersionA().getId();
                    Long b = relation.getPluginVersionB().getId();

                    return a != null
                            && b != null
                            && !a.equals(b)
                            && selectedIds.contains(a)
                            && selectedIds.contains(b);
                })
                .map(relation ->
                        new CompatibilityCheckResult.ManualConflictFinding(
                                relation.getId(),
                                relation.getPluginVersionA().getId(),
                                relation.getPluginVersionB().getId(),
                                relation.getDescription(),
                                relation.getEvidenceUrl()
                        )
                )
                .collect(Collectors.toList());
    }
}