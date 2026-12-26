package com.risk.dshr.service;

import com.risk.dshr.entity.*;
import com.risk.dshr.entity.enums.CheckVerdict;
import com.risk.dshr.entity.enums.FindingSeverity;
import com.risk.dshr.entity.enums.FindingType;
import com.risk.dshr.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class CheckRecordService {

    private static final int MAX_PLUGIN_COUNT = 20;

    private final CheckRecordRepository checkRecordRepository;
    private final DshVersionRepository dshVersionRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final SysUserRepository sysUserRepository;

    public CheckRecordService(
            CheckRecordRepository checkRecordRepository,
            DshVersionRepository dshVersionRepository,
            PluginVersionRepository pluginVersionRepository,
            SysUserRepository sysUserRepository
    ) {
        this.checkRecordRepository = checkRecordRepository;
        this.dshVersionRepository = dshVersionRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.sysUserRepository = sysUserRepository;
    }

    /**
     * 保存一次组合检查及其插件明细、风险发现。
     */
    @Transactional
    public CheckRecord saveCheckRecord(SaveCheckRecordRequest request) {
        validateRequest(request);

        if (request.userId() == null) {
            throw new IllegalArgumentException(
                    "访客检查不保存历史记录"
            );
        }

        SysUser user = sysUserRepository.findById(request.userId())
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "执行检查的用户不存在：" + request.userId()
                        )
                );

        DshVersion dshVersion =
                dshVersionRepository.findById(request.dshVersionId())
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "DSH 宿主版本不存在：" +
                                                request.dshVersionId()
                                )
                        );

        CheckRecord record = new CheckRecord(
                user,
                dshVersion,
                request.pluginVersionIds().size(),
                request.verdict(),
                request.parserVersion(),
                request.algorithmVersion(),
                request.inputSnapshot(),
                request.constraintSnapshot(),
                request.durationMs()
        );

        Set<Long> uniqueIds = new HashSet<>();

        for (Long pluginVersionId : request.pluginVersionIds()) {
            if (pluginVersionId == null || !uniqueIds.add(pluginVersionId)) {
                throw new IllegalArgumentException(
                        "插件版本 ID 不能为空且不能重复"
                );
            }

            PluginVersion pluginVersion =
                    pluginVersionRepository.findById(pluginVersionId)
                            .orElseThrow(() ->
                                    new EntityNotFoundException(
                                            "插件版本不存在：" + pluginVersionId
                                    )
                            );

            record.addItem(new CheckItem(pluginVersion));
        }

        for (FindingInput finding : request.findings()) {
            record.addFinding(new CheckFinding(
                    finding.findingType(),
                    finding.dependencyName(),
                    finding.severity(),
                    finding.evidenceSnapshot(),
                    finding.message()
            ));
        }

        return checkRecordRepository.saveAndFlush(record);
    }

    /**
     * 查询某用户的历史检查记录，按时间倒序。
     */
    public List<CheckRecord> findUserHistory(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户 ID 不合法");
        }

        if (!sysUserRepository.existsById(userId)) {
            throw new EntityNotFoundException(
                    "用户不存在：" + userId
            );
        }

        return checkRecordRepository
                .findByUserIdOrderByCreatedAtDesc(userId);
    }

    /**
     * 查询指定用户自己的某条历史记录。
     */
    public CheckRecord findUserRecord(Long userId, Long recordId) {
        if (userId == null || userId <= 0
                || recordId == null || recordId <= 0) {
            throw new IllegalArgumentException("用户 ID 或记录 ID 不合法");
        }

        return checkRecordRepository
                .findByIdAndUserId(recordId, userId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "未找到该用户的检查记录"
                        )
                );
    }

    private void validateRequest(SaveCheckRecordRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("检查记录请求不能为空");
        }

        if (request.dshVersionId() == null
                || request.dshVersionId() <= 0) {
            throw new IllegalArgumentException("宿主版本 ID 不合法");
        }

        if (request.pluginVersionIds() == null
                || request.pluginVersionIds().isEmpty()
                || request.pluginVersionIds().size() > MAX_PLUGIN_COUNT) {
            throw new IllegalArgumentException(
                    "插件版本数量必须在 1 到 20 之间"
            );
        }

        if (request.verdict() == null) {
            throw new IllegalArgumentException("检查结论不能为空");
        }

        validateRequiredText(request.parserVersion(), 40, "解析器版本");
        validateRequiredText(request.algorithmVersion(), 40, "算法版本");
        validateRequiredText(request.inputSnapshot(), -1, "输入快照");
        validateRequiredText(request.constraintSnapshot(), -1, "约束快照");

        if (request.durationMs() != null && request.durationMs() < 0) {
            throw new IllegalArgumentException("检查耗时不能小于 0");
        }

        if (request.findings() == null) {
            throw new IllegalArgumentException("检查发现列表不能为空");
        }

        for (FindingInput finding : request.findings()) {
            if (finding == null
                    || finding.findingType() == null
                    || finding.severity() == null
                    || finding.message() == null
                    || finding.message().isBlank()) {
                throw new IllegalArgumentException(
                        "检查发现的类型、严重级别和说明不能为空"
                );
            }

            if (finding.dependencyName() != null
                    && finding.dependencyName().length() > 200) {
                throw new IllegalArgumentException(
                        "依赖模块名称不能超过 200 个字符"
                );
            }
        }
    }

    private void validateRequiredText(
            String value,
            int maxLength,
            String fieldName
    ) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + "不能为空");
        }

        if (maxLength > 0 && value.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + "不能超过 " + maxLength + " 个字符"
            );
        }
    }

    public record SaveCheckRecordRequest(
            Long userId,
            Long dshVersionId,
            List<Long> pluginVersionIds,
            CheckVerdict verdict,
            String parserVersion,
            String algorithmVersion,
            String inputSnapshot,
            String constraintSnapshot,
            Long durationMs,
            List<FindingInput> findings
    ) {
    }

    public record FindingInput(
            FindingType findingType,
            String dependencyName,
            FindingSeverity severity,
            String evidenceSnapshot,
            String message
    ) {
    }
}