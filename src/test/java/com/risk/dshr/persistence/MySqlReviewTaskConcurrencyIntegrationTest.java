package com.risk.dshr.persistence;

import com.risk.dshr.entity.ReviewTask;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.*;
import com.risk.dshr.repository.ReviewTaskRepository;
import com.risk.dshr.repository.SysUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class MySqlReviewTaskConcurrencyIntegrationTest {

    @Autowired
    private ReviewTaskRepository reviewTaskRepository;

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void shouldAllowOnlyOnePendingTaskUnderConcurrentInsert()
            throws Exception {

        SysUser submitter = createPublisher();

        long targetId = UUID.randomUUID()
                .getMostSignificantBits() & Long.MAX_VALUE;

        CyclicBarrier barrier = new CyclicBarrier(2);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<String> first = executor.submit(
                    () -> insertPendingTaskConcurrently(
                            submitter.getId(),
                            targetId,
                            barrier
                    )
            );

            Future<String> second = executor.submit(
                    () -> insertPendingTaskConcurrently(
                            submitter.getId(),
                            targetId,
                            barrier
                    )
            );

            String firstResult = first.get(30, TimeUnit.SECONDS);
            String secondResult = second.get(30, TimeUnit.SECONDS);

            long successCount = java.util.stream.Stream.of(
                    firstResult,
                    secondResult
            ).filter("SUCCESS"::equals).count();

            long duplicateCount = java.util.stream.Stream.of(
                    firstResult,
                    secondResult
            ).filter("DUPLICATE"::equals).count();

            assertEquals(1L, successCount);
            assertEquals(1L, duplicateCount);

            long pendingCount = requiresNewTransaction().execute(status ->
                    reviewTaskRepository
                            .findAll()
                            .stream()
                            .filter(task ->
                                    task.getTargetType()
                                            == ReviewTargetType.PLUGIN
                                            && task.getTargetId()
                                            .equals(targetId)
                                            && task.getStatus()
                                            == ReviewTaskStatus.PENDING
                            )
                            .count()
            );

            assertEquals(1L, pendingCount);

        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldAllowNewPendingTaskAfterPreviousTaskIsCompleted() {
        SysUser submitter = createPublisher();

        long targetId = UUID.randomUUID()
                .getMostSignificantBits() & Long.MAX_VALUE;

        requiresNewTransaction().execute(status -> {
            ReviewTask oldTask = createTask(
                    submitter,
                    targetId,
                    ReviewTaskStatus.APPROVED
            );

            reviewTaskRepository.saveAndFlush(oldTask);

            ReviewTask newTask = createTask(
                    submitter,
                    targetId,
                    ReviewTaskStatus.PENDING
            );

            reviewTaskRepository.saveAndFlush(newTask);

            return null;
        });

        long count = requiresNewTransaction().execute(status ->
                reviewTaskRepository
                        .findAll()
                        .stream()
                        .filter(task ->
                                task.getTargetType()
                                        == ReviewTargetType.PLUGIN
                                        && task.getTargetId()
                                        .equals(targetId)
                        )
                        .count()
        );

        assertEquals(2L, count);
    }

    private String insertPendingTaskConcurrently(
            Long submitterId,
            Long targetId,
            CyclicBarrier barrier
    ) {
        try {
            requiresNewTransaction().execute(status -> {
                /*
                 * 两个事务必须先同时完成预检查。
                 * 如果只有 exists + save 而没有唯一索引，
                 * 两个事务都可能继续插入成功。
                 */
                boolean exists =
                        reviewTaskRepository
                                .existsByTargetTypeAndTargetIdAndStatus(
                                        ReviewTargetType.PLUGIN,
                                        targetId,
                                        ReviewTaskStatus.PENDING
                                );

                if (exists) {
                    throw new AssertionError(
                            "Barrier reached after an unexpected existing task"
                    );
                }

                awaitBarrier(barrier);

                SysUser submitter = sysUserRepository
                        .findById(submitterId)
                        .orElseThrow();

                ReviewTask task = createTask(
                        submitter,
                        targetId,
                        ReviewTaskStatus.PENDING
                );

                reviewTaskRepository.saveAndFlush(task);

                return null;
            });

            return "SUCCESS";

        } catch (DataIntegrityViolationException exception) {
            return "DUPLICATE";
        }
    }

    private void awaitBarrier(CyclicBarrier barrier) {
        try {
            barrier.await(15, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Concurrent test synchronization failed",
                    exception
            );
        }
    }

    private ReviewTask createTask(
            SysUser submitter,
            Long targetId,
            ReviewTaskStatus status
    ) {
        ReviewTask task = new ReviewTask();
        task.setTargetType(ReviewTargetType.PLUGIN);
        task.setTargetId(targetId);
        task.setSubmitter(submitter);
        task.setStatus(status);

        return task;
    }

    private SysUser createPublisher() {
        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        SysUser user = new SysUser(
                "concurrent_" + suffix.substring(0, 20),
                "integration-test-password-hash",
                "Concurrent Review Test",
                UserRole.PUBLISHER,
                UserStatus.ACTIVE
        );

        return sysUserRepository.saveAndFlush(user);
    }

    private TransactionTemplate requiresNewTransaction() {
        TransactionTemplate template =
                new TransactionTemplate(transactionManager);

        template.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );

        template.setIsolationLevel(
                TransactionDefinition.ISOLATION_READ_COMMITTED
        );

        return template;
    }
}