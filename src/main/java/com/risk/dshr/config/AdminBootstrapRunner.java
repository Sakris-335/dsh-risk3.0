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

@Component
public class AdminBootstrapRunner implements ApplicationRunner {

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