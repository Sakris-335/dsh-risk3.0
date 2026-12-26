package com.risk.dshr.config;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.PasswordPolicy;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 系统账号初始化。
 *
 * 启动时负责：
 * 1. 初始化元数据导入专用系统账号；
 * 2. 根据配置决定是否初始化管理员账号。
 *
 * 元数据导入账号与管理员初始化配置相互独立。
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    public static final String SYSTEM_METADATA_IMPORT_USERNAME =
            "system-metadata-import";

    private static final String SYSTEM_METADATA_IMPORT_DISPLAY_NAME =
            "System Metadata Importer";

    private final Environment environment;

    private final SysUserRepository sysUserRepository;

    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapRunner(
            Environment environment,
            SysUserRepository sysUserRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.environment = environment;
        this.sysUserRepository = sysUserRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        initializeSystemMetadataPublisher();

        initializeAdminIfEnabled();
    }

    /**
     * 初始化元数据导入专用 PUBLISHER 账号。
     *
     * 安全约束：
     * 1. 不依赖管理员初始化开关；
     * 2. 不使用公开默认密码；
     * 3. 不覆盖已有系统账号密码；
     * 4. 同名账号角色不正确时阻止启动；
     * 5. 系统账号被禁用时恢复为 ACTIVE。
     */
    private void initializeSystemMetadataPublisher() {
        var existing = sysUserRepository.findByUsername(
                SYSTEM_METADATA_IMPORT_USERNAME
        );

        if (existing.isPresent()) {
            SysUser systemUser = existing.get();

            if (systemUser.getRole() != UserRole.PUBLISHER) {
                throw new IllegalStateException(
                        "系统保留用户名 "
                                + SYSTEM_METADATA_IMPORT_USERNAME
                                + " 已被非 PUBLISHER 账号占用"
                );
            }

            if (systemUser.getStatus() != UserStatus.ACTIVE) {
                systemUser.setStatus(UserStatus.ACTIVE);
                sysUserRepository.save(systemUser);
            }

            return;
        }

        /*
         * 生成不可预测的随机密码。
         *
         * 明文密码不会被返回、记录或写入配置。
         * 系统内部导入流程直接通过用户 ID 使用该账号。
         */
        String randomPassword = UUID.randomUUID().toString();

        SysUser systemUser = new SysUser(
                SYSTEM_METADATA_IMPORT_USERNAME,
                passwordEncoder.encode(randomPassword),
                SYSTEM_METADATA_IMPORT_DISPLAY_NAME,
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        sysUserRepository.save(systemUser);
    }

    /**
     * 根据配置初始化管理员账号。
     *
     * 保留原有管理员初始化行为。
     */
    private void initializeAdminIfEnabled() {
        boolean enabled = Boolean.parseBoolean(
                environment.getProperty(
                        "dsh.admin.bootstrap.enabled",
                        "false"
                )
        );

        if (!enabled) {
            return;
        }

        String username = environment.getProperty(
                "dsh.admin.bootstrap.username"
        );

        String password = environment.getProperty(
                "dsh.admin.bootstrap.password"
        );

        if (username == null || username.isBlank()) {
            throw new IllegalStateException(
                    "管理员初始化已启用，但未配置 DSH_ADMIN_BOOTSTRAP_USERNAME"
            );
        }

        if (!username.matches("^[A-Za-z0-9._-]{3,50}$")) {
            throw new IllegalStateException(
                    "初始管理员用户名格式不正确"
            );
        }

        if (username.equalsIgnoreCase(
                SYSTEM_METADATA_IMPORT_USERNAME
        )) {
            throw new IllegalStateException(
                    "初始管理员用户名不能使用系统保留用户名"
            );
        }

        PasswordPolicy.validate(password);

        var existing = sysUserRepository.findByUsername(username);

        if (existing.isPresent()) {
            if (existing.get().getRole() != UserRole.ADMIN) {
                throw new IllegalStateException(
                        "初始管理员用户名已被非管理员账号占用"
                );
            }

            // 已存在管理员时不修改密码、不自动启用账号。
            return;
        }

        SysUser admin = new SysUser(
                username,
                passwordEncoder.encode(password),
                "System Administrator",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        sysUserRepository.save(admin);
    }
}