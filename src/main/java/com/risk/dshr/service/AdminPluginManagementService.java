package com.risk.dshr.service;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.exception.PluginManagementConflictException;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.AdminPluginResponse;
import com.risk.dshr.service.dto.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class AdminPluginManagementService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_KEYWORD_LENGTH = 150;

    private final PluginRepository pluginRepository;
    private final SysUserRepository sysUserRepository;
    private final AuditLogService auditLogService;

    public AdminPluginManagementService(
            PluginRepository pluginRepository,
            SysUserRepository sysUserRepository,
            AuditLogService auditLogService
    ) {
        this.pluginRepository = pluginRepository;
        this.sysUserRepository = sysUserRepository;
        this.auditLogService = auditLogService;
    }

    /**
     * 管理员分页查询全部插件。
     *
     * status 为空时查询所有状态。
     * keyword 支持名称、作者、包名、仓库地址模糊搜索。
     */
    @Transactional(readOnly = true)
    public PageResponse<AdminPluginResponse> findPage(
            CurrentUser currentUser,
            int page,
            int size,
            PluginStatus status,
            String keyword
    ) {
        requireAdmin(currentUser);
        validatePage(page, size);

        String normalizedKeyword = normalizeKeyword(keyword);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("updatedAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<Plugin> result = pluginRepository.searchForAdmin(
                status,
                normalizedKeyword,
                pageable
        );

        return PageResponse.from(
                result,
                AdminPluginResponse::from
        );
    }

    /**
     * 管理员下架或重新上架插件。
     *
     * 允许的状态流转：
     *
     * PUBLISHED -> DELISTED
     * DELISTED  -> PUBLISHED
     *
     * 重复提交当前状态是幂等操作，不重复写审计。
     * 其他状态不允许通过本接口修改。
     */
    @Transactional
    public AdminPluginResponse updateStatus(
            CurrentUser currentUser,
            Long pluginId,
            PluginStatus targetStatus
    ) {
        requireAdmin(currentUser);

        if (targetStatus != PluginStatus.DELISTED
                && targetStatus != PluginStatus.PUBLISHED) {
            throw new IllegalArgumentException(
                    "管理员插件状态操作只允许 DELISTED 或 PUBLISHED"
            );
        }

        Plugin plugin = findPluginForUpdate(pluginId);

        PluginStatus currentStatus = plugin.getStatus();

        // 幂等：重复下架或重复上架不产生额外审计。
        if (currentStatus == targetStatus) {
            return AdminPluginResponse.from(plugin);
        }

        if (targetStatus == PluginStatus.DELISTED) {
            if (currentStatus != PluginStatus.PUBLISHED) {
                throw new PluginManagementConflictException(
                        "只有 PUBLISHED 状态的插件才能下架"
                );
            }

            plugin.setStatus(PluginStatus.DELISTED);

            Plugin saved = pluginRepository.save(plugin);

            auditLogService.record(
                    currentUser,
                    "ADMIN_PLUGIN.DELIST",
                    "PLUGIN",
                    saved.getId(),
                    "管理员下架插件，name=" + saved.getName()
                            + ", previousStatus=PUBLISHED"
                            + ", currentStatus=DELISTED"
            );

            return AdminPluginResponse.from(saved);
        }

        if (targetStatus == PluginStatus.PUBLISHED) {
            if (currentStatus != PluginStatus.DELISTED) {
                throw new PluginManagementConflictException(
                        "只有 DELISTED 状态的插件才能重新上架"
                );
            }

            plugin.setStatus(PluginStatus.PUBLISHED);

            Plugin saved = pluginRepository.save(plugin);

            auditLogService.record(
                    currentUser,
                    "ADMIN_PLUGIN.REPUBLISH",
                    "PLUGIN",
                    saved.getId(),
                    "管理员重新上架插件，name=" + saved.getName()
                            + ", previousStatus=DELISTED"
                            + ", currentStatus=PUBLISHED"
            );

            return AdminPluginResponse.from(saved);
        }

        throw new IllegalArgumentException("不支持的插件状态操作");
    }

    /**
     * 管理员转移插件归属。
     *
     * 目标账号必须：
     * 1. 存在；
     * 2. 角色为 PUBLISHER；
     * 3. 状态为 ACTIVE。
     *
     * 原发布者与目标发布者相同则幂等成功。
     *
     * 插件行锁和目标用户行锁均在当前事务内持有。
     * 插件归属更新与审计记录同事务提交。
     */
    @Transactional
    public AdminPluginResponse transferOwnership(
            CurrentUser currentUser,
            Long pluginId,
            Long targetPublisherId
    ) {
        requireAdmin(currentUser);

        if (targetPublisherId == null || targetPublisherId <= 0) {
            throw new IllegalArgumentException(
                    "目标发布者 ID 必须大于0"
            );
        }

        Plugin plugin = findPluginForUpdate(pluginId);

        Long currentPublisherId = plugin.getPublisher() == null
                ? null
                : plugin.getPublisher().getId();

        // 幂等：归属已经是目标用户，不重复写审计。
        if (Objects.equals(currentPublisherId, targetPublisherId)) {
            return AdminPluginResponse.from(plugin);
        }

        SysUser targetPublisher = sysUserRepository
                .findByIdForUpdate(targetPublisherId)
                .orElseThrow(() ->
                        new EntityNotFoundException("目标发布者不存在")
                );

        if (targetPublisher.getRole() != UserRole.PUBLISHER) {
            throw new PluginManagementConflictException(
                    "目标账号不是 PUBLISHER 角色"
            );
        }

        if (targetPublisher.getStatus() != UserStatus.ACTIVE) {
            throw new PluginManagementConflictException(
                    "目标发布者账号未启用"
            );
        }

        String oldPublisher = plugin.getPublisher() == null
                ? "null"
                : plugin.getPublisher().getUsername();

        plugin.setPublisher(targetPublisher);

        Plugin saved = pluginRepository.save(plugin);

        auditLogService.record(
                currentUser,
                "ADMIN_PLUGIN.OWNER_TRANSFER",
                "PLUGIN",
                saved.getId(),
                "管理员转移插件归属，name=" + saved.getName()
                        + ", fromPublisher=" + oldPublisher
                        + ", fromPublisherId=" + currentPublisherId
                        + ", toPublisher=" + targetPublisher.getUsername()
                        + ", toPublisherId=" + targetPublisher.getId()
        );

        return AdminPluginResponse.from(saved);
    }

    private Plugin findPluginForUpdate(Long pluginId) {
        if (pluginId == null || pluginId <= 0) {
            throw new IllegalArgumentException("插件 ID 必须大于0");
        }

        return pluginRepository.findByIdForUpdate(pluginId)
                .orElseThrow(() ->
                        new EntityNotFoundException("插件不存在")
                );
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("需要管理员权限");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException(
                    "page 不能小于0"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size 必须在1到50之间"
            );
        }
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }

        String normalized = keyword.trim();

        if (normalized.length() > MAX_KEYWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "搜索关键字不能超过150个字符"
            );
        }

        return normalized;
    }
}
