package com.risk.dshr.service;

import com.risk.dshr.config.AdminBootstrapRunner;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.security.PasswordPolicy;
import com.risk.dshr.service.dto.AdminUserCreateRequest;
import com.risk.dshr.service.dto.AdminUserResponse;
import com.risk.dshr.service.dto.AdminUserResetPasswordRequest;
import com.risk.dshr.service.dto.AdminUserStatusRequest;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class AdminUserService {

    private final SysUserRepository sysUserRepository;

    private final PasswordEncoder passwordEncoder;

    private final AuditLogService auditLogService;

    public AdminUserService(
            SysUserRepository sysUserRepository,
            PasswordEncoder passwordEncoder,
            AuditLogService auditLogService
    ) {
        this.sysUserRepository = sysUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    /**
     * 查询全部系统账号。
     */
    @Transactional(readOnly = true)
    public List<AdminUserResponse> findAll(CurrentUser currentUser) {
        requireAdmin(currentUser);

        return sysUserRepository.findAllByOrderByIdAsc()
                .stream()
                .map(AdminUserResponse::from)
                .toList();
    }

    /**
     * 创建系统账号。
     *
     * 系统保留账号 system-metadata-import 不允许通过管理接口创建。
     */
    @Transactional
    public AdminUserResponse createUser(
            CurrentUser currentUser,
            AdminUserCreateRequest request
    ) {
        requireAdmin(currentUser);
        Objects.requireNonNull(request, "创建账号请求不能为空");

        String username = normalizeUsername(request.username());

        rejectReservedUsername(username);

        PasswordPolicy.validate(request.password());

        if (request.role() == null) {
            throw new IllegalArgumentException("用户角色不能为空");
        }

        if (sysUserRepository.existsByUsername(username)) {
            throw new IllegalStateException("用户名已存在");
        }

        String passwordHash = passwordEncoder.encode(
                request.password()
        );

        SysUser user = new SysUser(
                username,
                passwordHash,
                normalizeDisplayName(request.displayName()),
                request.role(),
                UserStatus.ACTIVE
        );

        SysUser saved = sysUserRepository.save(user);

        auditLogService.record(
                currentUser,
                "ADMIN_USER_CREATED",
                "SYS_USER",
                saved.getId(),
                "创建系统账号，username=" + username
                        + ", role=" + request.role().name()
        );

        return AdminUserResponse.from(saved);
    }

    /**
     * 管理员重置指定账号的密码。
     *
     * 系统元数据导入账号不允许通过管理员账号管理功能重置密码。
     */
    @Transactional
    public AdminUserResponse resetPassword(
            CurrentUser currentUser,
            Long userId,
            AdminUserResetPasswordRequest request
    ) {
        requireAdmin(currentUser);
        Objects.requireNonNull(request, "密码重置请求不能为空");

        PasswordPolicy.validate(request.newPassword());

        SysUser user = findUserForUpdate(userId);

        rejectReservedAccount(user);

        user.setPasswordHash(
                passwordEncoder.encode(request.newPassword())
        );

        // 密码重置后，立即使此前签发的所有 JWT 失效。
        user.invalidateSessions();

        SysUser saved = sysUserRepository.save(user);

        auditLogService.record(
                currentUser,
                "ADMIN_USER_PASSWORD_RESET",
                "SYS_USER",
                saved.getId(),
                "管理员重置账号密码，username=" + saved.getUsername()
        );

        return AdminUserResponse.from(saved);
    }

    /**
     * 启用或禁用账号。
     *
     * 安全约束：
     * 1. 不允许管理员禁用自己的账号；
     * 2. 不允许禁用最后一个 ACTIVE 管理员；
     * 3. 不允许修改系统元数据导入账号的状态。
     */
    @Transactional
    public AdminUserResponse updateStatus(
            CurrentUser currentUser,
            Long userId,
            AdminUserStatusRequest request
    ) {
        requireAdmin(currentUser);
        Objects.requireNonNull(request, "账号状态请求不能为空");

        if (request.status() == null) {
            throw new IllegalArgumentException("账号状态不能为空");
        }

        // 禁用操作先按固定顺序锁定 ACTIVE 管理员集合。
        // 所有并发禁用操作都先获取同一组锁，避免两个事务同时
        // 基于旧的 ACTIVE 管理员数量作出判断。
        List<SysUser> activeAdmins = List.of();

        if (request.status() == UserStatus.DISABLED) {
            activeAdmins = sysUserRepository.findByRoleAndStatusForUpdate(
                    UserRole.ADMIN,
                    UserStatus.ACTIVE
            );
        }

        // 再锁定目标用户，防止密码重置、禁用等操作并发覆盖状态。
        SysUser target = findUserForUpdate(userId);

        rejectReservedAccount(target);

        if (target.getId().equals(currentUser.userId())
                && request.status() == UserStatus.DISABLED) {
            throw new IllegalStateException(
                    "不能禁用当前登录的管理员账号"
            );
        }

        boolean disablingActiveAdmin =
                target.getRole() == UserRole.ADMIN
                        && target.getStatus() == UserStatus.ACTIVE
                        && request.status() == UserStatus.DISABLED;

        if (disablingActiveAdmin && activeAdmins.size() <= 1) {
            throw new IllegalStateException(
                    "不能禁用最后一个有效管理员账号"
            );
        }

        boolean disablingActiveAccount =
                target.getStatus() == UserStatus.ACTIVE
                        && request.status() == UserStatus.DISABLED;

        if (disablingActiveAccount) {
            // 账号从 ACTIVE 转为 DISABLED 时递增版本。
            target.invalidateSessions();
        }

        target.setStatus(request.status());

        SysUser saved = sysUserRepository.save(target);

        auditLogService.record(
                currentUser,
                "ADMIN_USER_STATUS_UPDATED",
                "SYS_USER",
                saved.getId(),
                "修改账号状态，username=" + saved.getUsername()
                        + ", status=" + request.status().name()
        );

        return AdminUserResponse.from(saved);
    }

    private SysUser findUserForUpdate(Long userId) {
        if (userId == null) {
            throw new EntityNotFoundException("用户不存在");
        }

        return sysUserRepository.findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new EntityNotFoundException("用户不存在")
                );
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException("需要管理员权限");
        }
    }

    /**
     * 禁止使用系统保留用户名创建普通账号。
     */
    private void rejectReservedUsername(String username) {
        if (username.equalsIgnoreCase(
                AdminBootstrapRunner.SYSTEM_METADATA_IMPORT_USERNAME
        )) {
            throw new IllegalArgumentException(
                    "该用户名为系统保留账号，不允许创建"
            );
        }
    }

    /**
     * 禁止通过普通账号管理接口修改系统导入账号。
     */
    private void rejectReservedAccount(SysUser user) {
        if (user.getUsername() != null
                && user.getUsername().equalsIgnoreCase(
                AdminBootstrapRunner.SYSTEM_METADATA_IMPORT_USERNAME
        )) {
            throw new IllegalStateException(
                    "系统元数据导入账号受保护，不能通过管理员账号管理接口修改"
            );
        }
    }

    private String normalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("用户名不能为空");
        }

        String normalized = username.trim();

        if (!normalized.matches("^[A-Za-z0-9._-]{3,50}$")) {
            throw new IllegalArgumentException("用户名格式不正确");
        }

        return normalized;
    }

    private String normalizeDisplayName(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return null;
        }

        String normalized = displayName.trim();

        if (normalized.length() > 50) {
            throw new IllegalArgumentException(
                    "显示名称长度不能超过50"
            );
        }

        return normalized;
    }
}