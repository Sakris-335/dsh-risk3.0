package com.risk.dshr.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class AnalysisRunAsyncExecutor {

    private final AnalysisRunExecutionService executionService;

    public AnalysisRunAsyncExecutor(
            AnalysisRunExecutionService executionService
    ) {
        this.executionService = executionService;
    }

    /**
     * 异步执行已经创建并提交事务的分析任务。
     *
     * AnalysisRunExecutionService 内部负责：
     * PENDING -> RUNNING -> COMPLETED / PARTIAL / FAILED。
     */
    @Async("analysisTaskExecutor")
    public void execute(Long analysisRunId) {
        executionService.execute(analysisRunId);
    }
}