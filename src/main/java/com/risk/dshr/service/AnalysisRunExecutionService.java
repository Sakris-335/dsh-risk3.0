package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.*;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.parser.ConstraintParser;
import com.risk.dshr.semver.solver.ConstraintSolver;
import com.risk.dshr.semver.solver.PluginConstraintIndex;
import com.risk.dshr.semver.solver.UnsatCoreExtractor;
import com.risk.dshr.service.dto.AnalysisRunResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * M4 全量约束分析执行服务。
 *
 * 分析范围：
 * 1. importBatchId = null：正式准入数据；
 * 2. importBatchId != null：指定导入批次成功导入的数据。
 *
 * 算法：
 * 1. 解析有效依赖声明；
 * 2. 构建依赖模块倒排索引；
 * 3. 仅对至少有两个有效声明的共同依赖模块求解；
 * 4. 对空交集模块提取一个代表性 MUS；
 * 5. 保存冲突候选和成员证据快照。
 *
 * 解析失败或重新解析失败的依赖单独统计，
 * 绝不作为 SAT 约束参与求解。
 *
 * 本服务不枚举插件子集，也不生成人工互斥关系。
 */
@Service
public class AnalysisRunExecutionService {

    private final AnalysisRunRepository analysisRunRepository;
    private final ConstraintConflictRepository conflictRepository;
    private final ConstraintConflictMemberRepository conflictMemberRepository;
    private final ReviewTaskRepository reviewTaskRepository;

    private final PluginVersionRepository pluginVersionRepository;
    private final PluginDependencyRepository dependencyRepository;
    private final ImportBatchRepository importBatchRepository;

    private final TransactionTemplate transactionTemplate;
    private final TransactionTemplate readOnlyTransactionTemplate;

    public AnalysisRunExecutionService(
            AnalysisRunRepository analysisRunRepository,
            ConstraintConflictRepository conflictRepository,
            ConstraintConflictMemberRepository conflictMemberRepository,
            ReviewTaskRepository reviewTaskRepository,
            PluginVersionRepository pluginVersionRepository,
            PluginDependencyRepository dependencyRepository,
            ImportBatchRepository importBatchRepository,
            PlatformTransactionManager transactionManager
    ) {
        this.analysisRunRepository = analysisRunRepository;
        this.conflictRepository = conflictRepository;
        this.conflictMemberRepository = conflictMemberRepository;
        this.reviewTaskRepository = reviewTaskRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dependencyRepository = dependencyRepository;
        this.importBatchRepository = importBatchRepository;

        this.transactionTemplate =
                new TransactionTemplate(transactionManager);

        this.readOnlyTransactionTemplate =
                new TransactionTemplate(transactionManager);

        this.readOnlyTransactionTemplate.setReadOnly(true);
    }

    /**
     * 执行指定分析任务。
     *
     * 任务必须处于 PENDING 状态。
     *
     * @param analysisRunId 分析任务 ID
     * @return 执行完成后的任务摘要
     */
    public AnalysisRunResponse execute(Long analysisRunId) {
        if (analysisRunId == null || analysisRunId <= 0) {
            throw new IllegalArgumentException("分析任务 ID 必须为正整数");
        }

        long startNanos = System.nanoTime();

        /*
         * 第一阶段：
         * 独立提交 RUNNING 状态。
         *
         * 不把整个分析过程包在一个事务中，
         * 否则运行期间数据库无法看到 RUNNING。
         */
        RunScope scope = markRunning(analysisRunId);

        AnalysisResult result = null;

        try {
            /*
             * 第二阶段：
             * 读取分析输入数据。
             */
            AnalysisInput input = loadInput(scope);

            /*
             * 第三阶段：
             * 构建倒排索引、执行约束交集和 MUS 提取。
             *
             * 此阶段只计算，不写入数据库。
             */
            result = analyze(input);

            /*
             * 第四阶段：
             * 保存候选冲突和 MUS 成员快照。
             */
            persistConflicts(analysisRunId, result.conflicts());

            /*
             * 第五阶段：
             * 更新最终任务状态和统计信息。
             *
             * 存在未知依赖时标记 PARTIAL，
             * 不将未知项误当作 SAT。
             */
            AnalysisRunStatus finalStatus =
                    result.unknownDependencyCount() > 0
                            ? AnalysisRunStatus.PARTIAL
                            : AnalysisRunStatus.COMPLETED;

            long durationMs = elapsedMillis(startNanos);

            return finishRun(
                    analysisRunId,
                    finalStatus,
                    result,
                    durationMs,
                    null
            );

        } catch (RuntimeException exception) {
            long durationMs = elapsedMillis(startNanos);

            /*
             * 即使分析中途发生异常，也单独提交 FAILED 状态。
             * 不吞掉异常，由上层 Controller 统一转换 API 错误响应。
             */
            try {
                finishRun(
                        analysisRunId,
                        AnalysisRunStatus.FAILED,
                        result,
                        durationMs,
                        safeMessage(exception)
                );
            } catch (RuntimeException stateException) {
                exception.addSuppressed(stateException);
            }

            throw exception;
        }
    }

    /**
     * 将任务从 PENDING 改为 RUNNING，并提交事务。
     */
    private RunScope markRunning(Long analysisRunId) {
        return transactionTemplate.execute(status -> {
            AnalysisRun run = analysisRunRepository.findById(analysisRunId)
                    .orElseThrow(() ->
                            new IllegalArgumentException("分析任务不存在")
                    );

            run.markRunning();

            analysisRunRepository.saveAndFlush(run);

            Long importBatchId = run.getImportBatch() == null
                    ? null
                    : run.getImportBatch().getId();

            return new RunScope(
                    run.getId(),
                    importBatchId
            );
        });
    }

    /**
     * 根据分析范围加载插件版本和依赖声明。
     */
    private AnalysisInput loadInput(RunScope scope) {
        return readOnlyTransactionTemplate.execute(status -> {
            List<PluginVersion> pluginVersions;

            if (scope.importBatchId() == null) {
                /*
                 * 正式数据：
                 * Plugin.PUBLISHED + PluginVersion.ACTIVE。
                 */
                pluginVersions =
                        pluginVersionRepository.findEligibleVersionsWithPlugin(
                                PluginVersionStatus.ACTIVE,
                                PluginStatus.PUBLISHED
                        );

            } else {
                /*
                 * 指定导入批次：
                 * 仅允许 COMPLETED / PARTIAL 批次。
                 */
                ImportBatch batch = importBatchRepository
                        .findById(scope.importBatchId())
                        .orElseThrow(() ->
                                new IllegalArgumentException("导入批次不存在")
                        );

                if (batch.getStatus() != ImportBatchStatus.COMPLETED
                        && batch.getStatus() != ImportBatchStatus.PARTIAL) {
                    throw new IllegalArgumentException(
                            "只能分析已完成或部分成功的导入批次"
                    );
                }

                pluginVersions =
                        pluginVersionRepository
                                .findActiveVersionsForImportBatch(
                                        scope.importBatchId(),
                                        ImportDetailStatus.IMPORTED,
                                        PluginVersionStatus.ACTIVE
                                );
            }

            if (pluginVersions.isEmpty()) {
                return new AnalysisInput(List.of(), List.of());
            }

            List<Long> pluginVersionIds = pluginVersions.stream()
                    .map(PluginVersion::getId)
                    .filter(Objects::nonNull)
                    .toList();

            if (pluginVersionIds.isEmpty()) {
                return new AnalysisInput(pluginVersions, List.of());
            }

            List<PluginDependency> dependencies =
                    dependencyRepository.findAllForAnalysis(
                            pluginVersionIds
                    );

            return new AnalysisInput(
                    pluginVersions,
                    dependencies
            );
        });
    }

    /**
     * 执行倒排索引、约束求解及 MUS 提取。
     */
    private AnalysisResult analyze(AnalysisInput input) {
        int pluginCount = input.pluginVersions().size();

        int validDependencyCount = 0;
        int unknownDependencyCount = 0;

        List<UnsatCoreExtractor.ConstraintEntry> entries =
                new ArrayList<>();

        /*
         * 通过 pluginVersionId + dependencyName
         * 将算法条目映射回数据库依赖实体。
         *
         * ConstraintEntry 的 pluginId 字段在现有算法中
         * 实际承载插件版本 ID，因此这里使用 pluginVersion.id。
         */
        Map<String, PluginDependency> dependencyByEntryKey =
                new HashMap<>();

        for (PluginDependency dependency : input.dependencies()) {
            if (dependency.getPluginVersion() == null
                    || dependency.getPluginVersion().getId() == null) {
                unknownDependencyCount++;
                continue;
            }

            /*
             * 状态不是 PARSED：
             * 单独计入 UNKNOWN，不参与求解。
             */
            if (dependency.getParseStatus() != DependencyParseStatus.PARSED) {
                unknownDependencyCount++;
                continue;
            }

            VersionConstraint parsed;

            try {
                /*
                 * 不直接信任数据库中的 normalized_constraint。
                 * 使用原始表达式重新解析，确保当前算法版本
                 * 能够实际理解该约束。
                 */
                parsed = ConstraintParser.parse(
                        dependency.getRawConstraint()
                );

            } catch (IllegalArgumentException exception) {
                /*
                 * 即使数据库状态标记 PARSED，
                 * 如果原始表达式重新解析失败，也必须作为 UNKNOWN。
                 */
                unknownDependencyCount++;
                continue;
            }

            Long pluginVersionId =
                    dependency.getPluginVersion().getId();

            String moduleName = dependency.getDependencyName();

            if (moduleName == null || moduleName.isBlank()) {
                unknownDependencyCount++;
                continue;
            }

            String entryKey = entryKey(pluginVersionId, moduleName);

            /*
             * 同一插件版本、同一模块在数据库中有唯一约束。
             * 如果数据异常导致重复，拒绝覆盖，避免 MUS 来源错乱。
             */
            if (dependencyByEntryKey.putIfAbsent(
                    entryKey,
                    dependency
            ) != null) {
                throw new IllegalStateException(
                        "发现重复依赖声明，插件版本 ID="
                                + pluginVersionId
                                + "，依赖模块="
                                + moduleName
                );
            }

            entries.add(
                    new UnsatCoreExtractor.ConstraintEntry(
                            String.valueOf(pluginVersionId),
                            moduleName,
                            parsed
                    )
            );

            validDependencyCount++;
        }

        /*
         * 构建已有 PluginConstraintIndex。
         *
         * moduleIndex：
         * dependencyName -> 多个插件版本的约束声明。
         *
         * 不枚举插件子集。
         */
        PluginConstraintIndex index =
                new PluginConstraintIndex(entries);

        List<PreparedConflict> conflicts = new ArrayList<>();

        int commonModuleGroupCount = 0;

        for (String moduleName : index.getModuleNames()) {
            List<UnsatCoreExtractor.ConstraintEntry> moduleEntries =
                    index.findByModule(moduleName);

            /*
             * 只有至少两个有效声明的共同依赖模块才分析。
             *
             * 单个插件声明无法构成跨插件共同依赖冲突组。
             */
            if (moduleEntries.size() < 2) {
                continue;
            }

            commonModuleGroupCount++;

            List<VersionConstraint> constraints = moduleEntries.stream()
                    .map(UnsatCoreExtractor.ConstraintEntry::getConstraint)
                    .toList();

            /*
             * 每次只求解一个依赖模块。
             * 不把不同模块的约束错误地合并成同一个变量。
             */
            ConstraintSolver.SolveResult solveResult =
                    ConstraintSolver.solve(
                            Map.of(moduleName, constraints)
                    );

            if (solveResult.getStatus() == ConstraintSolver.Status.SAT) {
                continue;
            }

            /*
             * 当前模块约束交集为空：
             * 提取一个代表性 MUS。
             */
            UnsatCoreExtractor.UnsatCore mus =
                    UnsatCoreExtractor.extract(moduleEntries);

            if (mus.isEmpty() || !mus.isMinimal()) {
                throw new IllegalStateException(
                        "约束交集为空，但 MUS 提取未返回有效极小核心："
                                + moduleName
                );
            }

            /*
             * 再次验证：
             * 1. MUS 整体必须 UNSAT；
             * 2. 删除任意一个成员后必须 SAT。
             *
             * 不将算法的 minimal 标志作为唯一证据。
             */
            verifyMus(moduleName, mus.getEntries());

            List<PluginDependency> musDependencies =
                    new ArrayList<>();

            for (UnsatCoreExtractor.ConstraintEntry musEntry
                    : mus.getEntries()) {

                Long pluginVersionId = parsePluginVersionId(
                        musEntry.getPluginId()
                );

                PluginDependency dependency =
                        dependencyByEntryKey.get(
                                entryKey(pluginVersionId, moduleName)
                        );

                if (dependency == null) {
                    throw new IllegalStateException(
                            "无法将 MUS 成员映射回依赖记录："
                                    + musEntry.getPluginId()
                    );
                }

                musDependencies.add(dependency);
            }

            String evidenceSnapshot = buildEvidenceSnapshot(
                    moduleName,
                    moduleEntries,
                    mus.getEntries(),
                    solveResult.getModuleIntersections()
                            .get(moduleName)
                            .toString(),
                    dependencyByEntryKey
            );

            conflicts.add(
                    new PreparedConflict(
                            moduleName,
                            musDependencies,
                            evidenceSnapshot
                    )
            );
        }

        return new AnalysisResult(
                pluginCount,
                validDependencyCount,
                unknownDependencyCount,
                commonModuleGroupCount,
                conflicts
        );
    }

    /**
     * 验证 MUS 的不可满足性和包含意义上的极小性。
     */
    private void verifyMus(
            String moduleName,
            List<UnsatCoreExtractor.ConstraintEntry> musEntries
    ) {
        if (musEntries.isEmpty()) {
            throw new IllegalStateException("MUS 不能为空");
        }

        List<VersionConstraint> allConstraints = musEntries.stream()
                .map(UnsatCoreExtractor.ConstraintEntry::getConstraint)
                .toList();

        ConstraintSolver.SolveResult fullResult =
                ConstraintSolver.solve(
                        Map.of(moduleName, allConstraints)
                );

        if (fullResult.getStatus() != ConstraintSolver.Status.UNSAT) {
            throw new IllegalStateException(
                    "MUS 二次验证失败：完整核心不是 UNSAT"
            );
        }

        for (int i = 0; i < musEntries.size(); i++) {
            List<UnsatCoreExtractor.ConstraintEntry> reduced =
                    new ArrayList<>(musEntries);

            reduced.remove(i);

            List<VersionConstraint> reducedConstraints =
                    reduced.stream()
                            .map(UnsatCoreExtractor.ConstraintEntry::getConstraint)
                            .toList();

            ConstraintSolver.SolveResult reducedResult =
                    ConstraintSolver.solve(
                            Map.of(moduleName, reducedConstraints)
                    );

            if (reducedResult.getStatus() != ConstraintSolver.Status.SAT) {
                throw new IllegalStateException(
                        "MUS 二次验证失败：删除成员 "
                                + i
                                + " 后仍然 UNSAT"
                );
            }
        }
    }

    /**
     * 持久化候选冲突及其 MUS 成员。
     *
     * 每个冲突候选及其全部成员在同一事务中提交。
     */
    private void persistConflicts(
            Long analysisRunId,
            List<PreparedConflict> preparedConflicts
    ) {
        if (preparedConflicts.isEmpty()) {
            return;
        }
    
        transactionTemplate.executeWithoutResult(status -> {
            AnalysisRun run = analysisRunRepository.findById(analysisRunId)
                    .orElseThrow(() ->
                            new IllegalArgumentException("分析任务不存在")
                    );
    
            SysUser submitter = run.getCreatedBy();
    
            if (submitter == null) {
                throw new IllegalStateException(
                        "分析任务缺少创建管理员，无法创建候选审核任务"
                );
            }
    
            for (PreparedConflict prepared : preparedConflicts) {
                ConstraintConflict conflict =
                        new ConstraintConflict(
                                run,
                                prepared.dependencyName(),
                                ConstraintConflictType.EMPTY_INTERSECTION,
                                ConstraintConflictExtractionType.REPRESENTATIVE_MUS,
                                prepared.members().size(),
                                prepared.evidenceSnapshot()
                        );
    
                ConstraintConflict savedConflict =
                        conflictRepository.saveAndFlush(conflict);
    
                List<ConstraintConflictMember> members =
                        new ArrayList<>();
    
                for (PluginDependency dependency : prepared.members()) {
                    PluginVersion pluginVersion =
                            dependency.getPluginVersion();
    
                    members.add(
                            new ConstraintConflictMember(
                                    savedConflict,
                                    pluginVersion,
                                    dependency,
                                    dependency.getRawConstraint(),
                                    ConstraintParser.parse(
                                            dependency.getRawConstraint()
                                    ).toString()
                            )
                    );
                }
    
                conflictMemberRepository.saveAll(members);
    
                /*
                 * 自动候选审核任务。
                 *
                 * submitter 使用启动本次分析任务的管理员。
                 * CONSTRAINT_CONFLICT 不是发布者提交的审核目标，
                 * 而是系统分析后自动产生的管理员审核任务。
                 *
                 * 候选、MUS 成员、审核任务在同一个事务中提交。
                 */
                ReviewTask reviewTask = new ReviewTask();
                reviewTask.setTargetType(
                        ReviewTargetType.CONSTRAINT_CONFLICT
                );
                reviewTask.setTargetId(savedConflict.getId());
                reviewTask.setSubmitter(submitter);
                reviewTask.setStatus(ReviewTaskStatus.PENDING);
    
                reviewTaskRepository.saveAndFlush(reviewTask);
            }
        });
    }

    /**
     * 更新最终任务状态。
     */
    private AnalysisRunResponse finishRun(
            Long analysisRunId,
            AnalysisRunStatus finalStatus,
            AnalysisResult result,
            long durationMs,
            String errorSummary
    ) {
        return transactionTemplate.execute(status -> {
            AnalysisRun run = analysisRunRepository.findById(analysisRunId)
                    .orElseThrow(() ->
                            new IllegalArgumentException("分析任务不存在")
                    );

            int pluginCount = result == null ? 0 : result.pluginCount();
            int dependencyCount =
                    result == null ? 0 : result.dependencyCount();
            int unknownCount =
                    result == null ? 0 : result.unknownDependencyCount();
            int groupCount =
                    result == null ? 0 : result.groupCount();
            int candidateCount =
                    result == null ? 0 : result.conflicts().size();

            run.finish(
                    finalStatus,
                    pluginCount,
                    dependencyCount,
                    unknownCount,
                    groupCount,
                    candidateCount,
                    durationMs,
                    errorSummary
            );

            analysisRunRepository.saveAndFlush(run);

            return AnalysisRunResponse.from(run);
        });
    }

    /**
     * 生成 MUS 证据快照。
     *
     * 保存整个共同依赖组的声明，以及最终 MUS 成员 ID。
     * rawConstraint 必须读取数据库原始表达式，不进行反向拼接。
     */
    private String buildEvidenceSnapshot(
            String moduleName,
            List<UnsatCoreExtractor.ConstraintEntry> allEntries,
            List<UnsatCoreExtractor.ConstraintEntry> musEntries,
            String intersection,
            Map<String, PluginDependency> dependencyByEntryKey
    ) {
        Set<String> musPluginVersionIds = new LinkedHashSet<>();
    
        for (UnsatCoreExtractor.ConstraintEntry entry : musEntries) {
            musPluginVersionIds.add(entry.getPluginId());
        }
    
        StringBuilder json = new StringBuilder(1024);
    
        json.append("{");
        json.append("\"moduleName\":\"")
                .append(jsonEscape(moduleName))
                .append("\",");
    
        json.append("\"conflictType\":\"EMPTY_INTERSECTION\",");
        json.append("\"intersection\":\"")
                .append(jsonEscape(intersection))
                .append("\",");
    
        json.append("\"extractionType\":\"REPRESENTATIVE_MUS\",");
        json.append("\"musMinimal\":true,");
        json.append("\"musVerified\":true,");
    
        json.append("\"musPluginVersionIds\":[");
        appendJsonStrings(json, musPluginVersionIds);
        json.append("],");
    
        json.append("\"declarations\":[");
    
        for (int i = 0; i < allEntries.size(); i++) {
            UnsatCoreExtractor.ConstraintEntry entry = allEntries.get(i);
    
            Long pluginVersionId = parsePluginVersionId(entry.getPluginId());
    
            PluginDependency dependency = dependencyByEntryKey.get(
                    entryKey(pluginVersionId, moduleName)
            );
    
            if (dependency == null) {
                throw new IllegalStateException(
                        "生成证据快照时无法找到原始依赖记录："
                                + pluginVersionId + "/" + moduleName
                );
            }
    
            if (i > 0) {
                json.append(",");
            }
    
            json.append("{");
    
            json.append("\"dependencyId\":\"")
                    .append(dependency.getId())
                    .append("\",");
    
            json.append("\"pluginVersionId\":\"")
                    .append(pluginVersionId)
                    .append("\",");
    
            json.append("\"pluginName\":\"")
                    .append(jsonEscape(
                            dependency.getPluginVersion()
                                    .getPlugin()
                                    .getName()
                    ))
                    .append("\",");
    
            json.append("\"pluginVersion\":\"")
                    .append(jsonEscape(
                            dependency.getPluginVersion().getVersion()
                    ))
                    .append("\",");
    
            json.append("\"dependencyName\":\"")
                    .append(jsonEscape(entry.getModuleName()))
                    .append("\",");
    
            json.append("\"rawConstraint\":\"")
                    .append(jsonEscape(dependency.getRawConstraint()))
                    .append("\",");
    
            json.append("\"normalizedConstraint\":\"")
                    .append(jsonEscape(entry.getConstraint().toString()))
                    .append("\",");
    
            json.append("\"isMusMember\":")
                    .append(musPluginVersionIds.contains(entry.getPluginId()));
    
            json.append("}");
        }
    
        json.append("]");
        json.append("}");
    
        return json.toString();
    }

    private void appendJsonStrings(
            StringBuilder json,
            Collection<String> values
    ) {
        int index = 0;

        for (String value : values) {
            if (index++ > 0) {
                json.append(",");
            }

            json.append("\"")
                    .append(jsonEscape(value))
                    .append("\"");
        }
    }

    /**
     * JSON 字符串转义。
     *
     * 不依赖不同 Jackson 大版本的 ObjectMapper 包名。
     */
    private String jsonEscape(String value) {
        if (value == null) {
            return "";
        }

        StringBuilder escaped = new StringBuilder(value.length() + 16);

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            switch (c) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (c < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) c));
                    } else {
                        escaped.append(c);
                    }
                }
            }
        }

        return escaped.toString();
    }

    private String entryKey(Long pluginVersionId, String moduleName) {
        return pluginVersionId + "\u0000" + moduleName;
    }

    private Long parsePluginVersionId(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "MUS 中存在非法插件版本 ID：" + value,
                    exception
            );
        }
    }

    private long elapsedMillis(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startNanos
        );
    }

    private String safeMessage(Throwable throwable) {
        String message = throwable.getMessage();

        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }

        return message.length() <= 4000
                ? message
                : message.substring(0, 4000);
    }

    private record RunScope(
            Long analysisRunId,
            Long importBatchId
    ) {
    }

    private record AnalysisInput(
            List<PluginVersion> pluginVersions,
            List<PluginDependency> dependencies
    ) {
    }

    private record PreparedConflict(
            String dependencyName,
            List<PluginDependency> members,
            String evidenceSnapshot
    ) {
    }

    private record AnalysisResult(
            int pluginCount,
            int dependencyCount,
            int unknownDependencyCount,
            int groupCount,
            List<PreparedConflict> conflicts
    ) {
    }
}
