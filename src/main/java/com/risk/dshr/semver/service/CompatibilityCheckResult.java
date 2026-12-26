package com.risk.dshr.semver.service;

import com.risk.dshr.semver.solver.UnsatCoreExtractor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 插件组合兼容性检测结果。
 *
 * status 只表达依赖版本约束求解结果。
 * 人工关系发现单独保留，不混入 SAT/UNSAT/MUS。
 */
public final class CompatibilityCheckResult {

    public enum Status {
        SAT,
        UNSAT,
        UNKNOWN
    }

    /**
     * 已审核人工互斥关系的检查结果摘要。
     */
    public static final class ManualConflictFinding {

        private final Long relationId;
        private final Long pluginVersionAId;
        private final Long pluginVersionBId;
        private final String description;
        private final String evidenceUrl;

        public ManualConflictFinding(
                Long relationId,
                Long pluginVersionAId,
                Long pluginVersionBId,
                String description,
                String evidenceUrl
        ) {
            this.relationId = relationId;
            this.pluginVersionAId = pluginVersionAId;
            this.pluginVersionBId = pluginVersionBId;
            this.description = description;
            this.evidenceUrl = evidenceUrl;
        }

        public Long getRelationId() {
            return relationId;
        }

        public Long getPluginVersionAId() {
            return pluginVersionAId;
        }

        public Long getPluginVersionBId() {
            return pluginVersionBId;
        }

        public String getDescription() {
            return description;
        }

        public String getEvidenceUrl() {
            return evidenceUrl;
        }
    }

    private final Status status;
    private final List<String> selectedPluginIds;
    private final List<UnsatCoreExtractor.ConstraintEntry> unsatCoreEntries;
    private final List<String> unsatPluginIds;
    private final List<String> unsatModuleNames;
    private final List<String> unknownReasons;
    private final List<ManualConflictFinding> manualConflictFindings;
    private final String message;

    private CompatibilityCheckResult(
            Status status,
            List<String> selectedPluginIds,
            List<UnsatCoreExtractor.ConstraintEntry> unsatCoreEntries,
            List<String> unsatPluginIds,
            List<String> unsatModuleNames,
            List<String> unknownReasons,
            List<ManualConflictFinding> manualConflictFindings,
            String message
    ) {
        this.status = status;
        this.selectedPluginIds = immutableList(selectedPluginIds);
        this.unsatCoreEntries = immutableList(unsatCoreEntries);
        this.unsatPluginIds = immutableList(unsatPluginIds);
        this.unsatModuleNames = immutableList(unsatModuleNames);
        this.unknownReasons = immutableList(unknownReasons);
        this.manualConflictFindings = immutableList(manualConflictFindings);
        this.message = message;
    }

    public static CompatibilityCheckResult sat(
            List<String> selectedPluginIds
    ) {
        return sat(selectedPluginIds, Collections.emptyList());
    }

    public static CompatibilityCheckResult sat(
            List<String> selectedPluginIds,
            List<ManualConflictFinding> findings
    ) {
        return new CompatibilityCheckResult(
                Status.SAT,
                selectedPluginIds,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                findings,
                findings.isEmpty()
                        ? "No version constraint conflict was found."
                        : "Version constraints are satisfiable, but verified manual conflicts were found."
        );
    }

    public static CompatibilityCheckResult unsat(
            List<String> selectedPluginIds,
            List<UnsatCoreExtractor.ConstraintEntry> coreEntries,
            List<String> pluginIds,
            List<String> moduleNames
    ) {
        return unsat(
                selectedPluginIds,
                coreEntries,
                pluginIds,
                moduleNames,
                Collections.emptyList()
        );
    }

    public static CompatibilityCheckResult unsat(
            List<String> selectedPluginIds,
            List<UnsatCoreExtractor.ConstraintEntry> coreEntries,
            List<String> pluginIds,
            List<String> moduleNames,
            List<ManualConflictFinding> findings
    ) {
        return new CompatibilityCheckResult(
                Status.UNSAT,
                selectedPluginIds,
                coreEntries,
                pluginIds,
                moduleNames,
                Collections.emptyList(),
                findings,
                findings.isEmpty()
                        ? "Version constraints are inconsistent."
                        : "Version constraints are inconsistent, and verified manual conflicts were also found."
        );
    }

    public static CompatibilityCheckResult unknown(
            List<String> selectedPluginIds,
            List<String> reasons
    ) {
        return unknown(
                selectedPluginIds,
                reasons,
                Collections.emptyList()
        );
    }

    public static CompatibilityCheckResult unknown(
            List<String> selectedPluginIds,
            List<String> reasons,
            List<ManualConflictFinding> findings
    ) {
        return new CompatibilityCheckResult(
                Status.UNKNOWN,
                selectedPluginIds,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                reasons,
                findings,
                findings.isEmpty()
                        ? "Compatibility cannot be determined from the available metadata."
                        : "Dependency compatibility cannot be determined, but verified manual conflicts were found."
        );
    }

    private static <T> List<T> immutableList(List<T> source) {
        if (source == null) {
            return Collections.emptyList();
        }

        return Collections.unmodifiableList(
                new ArrayList<>(source)
        );
    }

    public Status getStatus() {
        return status;
    }

    public List<String> getSelectedPluginIds() {
        return selectedPluginIds;
    }

    public List<UnsatCoreExtractor.ConstraintEntry> getUnsatCoreEntries() {
        return unsatCoreEntries;
    }

    public List<String> getUnsatPluginIds() {
        return unsatPluginIds;
    }

    public List<String> getUnsatModuleNames() {
        return unsatModuleNames;
    }

    public List<String> getUnknownReasons() {
        return unknownReasons;
    }

    public List<ManualConflictFinding> getManualConflictFindings() {
        return manualConflictFindings;
    }

    public String getMessage() {
        return message;
    }

    public boolean isSatisfiable() {
        return status == Status.SAT;
    }

    public boolean isUnsatisfiable() {
        return status == Status.UNSAT;
    }

    public boolean isUnknown() {
        return status == Status.UNKNOWN;
    }

    /**
     * 是否发现已审核的人工互斥关系。
     */
    public boolean hasManualConflicts() {
        return !manualConflictFindings.isEmpty();
    }
}