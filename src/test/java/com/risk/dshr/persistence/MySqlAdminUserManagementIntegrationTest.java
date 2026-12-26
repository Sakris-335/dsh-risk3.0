package com.risk.dshr.persistence;

import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.AuditLogRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AdminUserService;
import com.risk.dshr.service.dto.AdminUserCreateRequest;
import com.risk.dshr.service.dto.AdminUserResetPasswordRequest;
import com.risk.dshr.service.dto.AdminUserStatusRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
@Transactional
class MySqlAdminUserManagementIntegrationTest {

    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void shouldCreateResetAndDisableUserWithAuditRecords() {
        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12);

        SysUser admin = sysUserRepository.saveAndFlush(
                new SysUser(
                        "account_admin_" + suffix,
                        "test-admin-hash",
                        "Account Test Admin",
                        UserRole.ADMIN,
                        UserStatus.ACTIVE
                )
        );

        CurrentUser currentUser = new CurrentUser(
                admin.getId(),
                admin.getUsername(),
                UserRole.ADMIN
        );

        long auditBaseline = auditLogRepository.count();

        // 一、创建发布者账号。

        var created = adminUserService.createUser(
                currentUser,
                new AdminUserCreateRequest(
                        "account_pub_" + suffix,
                        "StrongPassword!23",
                        "Account Test Publisher",
                        UserRole.PUBLISHER
                )
        );

        assertNotNull(created.id());
        assertEquals(UserRole.PUBLISHER, created.role());
        assertEquals(UserStatus.ACTIVE, created.status());

        SysUser persisted = sysUserRepository.findById(
                created.id()
        ).orElseThrow();

        assertTrue(
                passwordEncoder.matches(
                        "StrongPassword!23",
                        persisted.getPasswordHash()
                )
        );

        // 二、重置密码。

        adminUserService.resetPassword(
                currentUser,
                created.id(),
                new AdminUserResetPasswordRequest(
                        "AnotherStrong!45"
                )
        );

        persisted = sysUserRepository.findById(
                created.id()
        ).orElseThrow();

        assertTrue(
                passwordEncoder.matches(
                        "AnotherStrong!45",
                        persisted.getPasswordHash()
                )
        );

        assertFalse(
                passwordEncoder.matches(
                        "StrongPassword!23",
                        persisted.getPasswordHash()
                )
        );

        // 三、禁用账号。

        var disabled = adminUserService.updateStatus(
                currentUser,
                created.id(),
                new AdminUserStatusRequest(UserStatus.DISABLED)
        );

        assertEquals(UserStatus.DISABLED, disabled.status());

        SysUser disabledUser = sysUserRepository.findById(
                created.id()
        ).orElseThrow();

        assertEquals(UserStatus.DISABLED, disabledUser.getStatus());

        // 四、验证三个账号操作均产生审计记录。

        assertEquals(
                auditBaseline + 3,
                auditLogRepository.count()
        );
    }
}