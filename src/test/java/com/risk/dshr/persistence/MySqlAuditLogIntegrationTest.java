package com.risk.dshr.persistence;

import com.risk.dshr.entity.AuditLog;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.AuditLogRepository;
import com.risk.dshr.repository.SysUserRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.AuditLogService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=update"
})
@Transactional
class MySqlAuditLogIntegrationTest {

    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void shouldPersistAndQueryAuditLogFromMysql() {
        SysUser operator = createUser();

        CurrentUser currentUser = currentUser(operator);

        auditLogService.record(
                currentUser,
                "REVIEW.APPROVE",
                "PLUGIN",
                90001L,
                "管理员审核通过"
        );

        entityManager.flush();
        entityManager.clear();

        var result = auditLogRepository.search(
                operator.getId(),
                "REVIEW.APPROVE",
                90001L,
                null,
                null,
                null,
                PageRequest.of(0, 10)
        );

        assertEquals(1, result.getTotalElements());
        assertEquals(1, result.getContent().size());

        AuditLog persisted = result.getContent().get(0);

        assertNotNull(persisted.getId());
        assertEquals(
                operator.getId(),
                persisted.getOperator().getId()
        );
        assertEquals(
                "REVIEW.APPROVE",
                persisted.getAction()
        );
        assertEquals("PLUGIN", persisted.getTargetType());
        assertEquals(90001L, persisted.getTargetId());
        assertEquals(
                "管理员审核通过",
                persisted.getDetailSummary()
        );
        assertNotNull(persisted.getCreatedAt());
    }

    @Test
    void shouldPreventDeletingAuditLogThroughJpa() {
        SysUser operator = createUser();

        auditLogService.record(
                currentUser(operator),
                "REVIEW.REJECT",
                "CLAIM",
                90002L,
                "管理员驳回审核任务"
        );

        entityManager.flush();
        entityManager.clear();

        AuditLog persisted = auditLogRepository.search(
                        operator.getId(),
                        "REVIEW.REJECT",
                        90002L,
                        null,
                        null,
                        null,
                        PageRequest.of(0, 10)
                )
                .getContent()
                .get(0);

        assertThrows(
                RuntimeException.class,
                () -> {
                    entityManager.remove(persisted);
                    entityManager.flush();
                }
        );
    }

    @Test
    void auditLogShouldRollbackWithBusinessTransaction() {
        /*
         * 先在独立事务中创建操作者并提交，
         * 确保后续独立事务可以查询到该用户。
         */
        Long operatorId = requiresNewTransaction()
                .execute(status -> createUser().getId());

        assertNotNull(operatorId);

        String username = sysUserRepository.findById(operatorId)
                .orElseThrow()
                .getUsername();

        CurrentUser currentUser = new CurrentUser(
                operatorId,
                username,
                UserRole.ADMIN
        );

        long targetId = Math.abs(UUID.randomUUID().getMostSignificantBits());

        /*
         * 写入审计后主动抛出异常。
         * 审计记录必须随当前事务一起回滚。
         */
        assertThrows(
                IllegalStateException.class,
                () -> requiresNewTransaction().execute(status -> {
                    auditLogService.record(
                            currentUser,
                            "TEST.ROLLBACK",
                            "PLUGIN",
                            targetId,
                            "用于验证事务回滚"
                    );

                    throw new IllegalStateException(
                            "Force transaction rollback"
                    );
                })
        );

        /*
         * 另开事务查询，不能使用之前事务中的一级缓存。
         */
        Long total = requiresNewTransaction().execute(status ->
                auditLogRepository.search(
                        operatorId,
                        "TEST.ROLLBACK",
                        targetId,
                        null,
                        null,
                        null,
                        PageRequest.of(0, 10)
                ).getTotalElements()
        );

        assertNotNull(total);
        assertEquals(0L, total);
    }

    private SysUser createUser() {
        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        SysUser user = new SysUser(
                "audit_" + suffix.substring(0, 20),
                "integration-test-password-hash",
                "Audit Integration Test",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );

        return sysUserRepository.saveAndFlush(user);
    }

    private CurrentUser currentUser(SysUser user) {
        return new CurrentUser(
                user.getId(),
                user.getUsername(),
                user.getRole()
        );
    }

    private TransactionTemplate requiresNewTransaction() {
        TransactionTemplate template =
                new TransactionTemplate(transactionManager);

        template.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );

        return template;
    }
}