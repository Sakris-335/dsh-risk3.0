package com.risk.dshr.service.dto;

import com.risk.dshr.entity.AnalysisRun;
import com.risk.dshr.entity.enums.AnalysisRunStatus;

import java.time.LocalDateTime;

public record AnalysisRunResponse(
        Long id,
        String datasetVersion,
        Long importBatchId,
        String parserVersion,
        String algorithmVersion,
        AnalysisRunStatus status,
        int pluginCount,
        int dependencyCount,
        int unknownDependencyCount,
        int groupCount,
        int candidateCount,
        Long durationMs,
        String errorSummary,
        Long createdById,
        LocalDateTime createdAt
) {

    public static AnalysisRunResponse from(AnalysisRun run) {
        return new AnalysisRunResponse(
                run.getId(),
                run.getDatasetVersion(),
                run.getImportBatch() == null
                        ? null
                        : run.getImportBatch().getId(),
                run.getParserVersion(),
                run.getAlgorithmVersion(),
                run.getStatus(),
                run.getPluginCount(),
                run.getDependencyCount(),
                run.getUnknownDependencyCount(),
                run.getGroupCount(),
                run.getCandidateCount(),
                run.getDurationMs(),
                run.getErrorSummary(),
                run.getCreatedBy() == null
                        ? null
                        : run.getCreatedBy().getId(),
                run.getCreatedAt()
        );
    }
}