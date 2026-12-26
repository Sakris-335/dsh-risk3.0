package com.risk.dshr.repository;

import com.risk.dshr.entity.ReviewTask;
import com.risk.dshr.entity.enums.ReviewTargetType;
import com.risk.dshr.entity.enums.ReviewTaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewTaskRepository
        extends JpaRepository<ReviewTask, Long> {

    List<ReviewTask> findByStatusOrderByCreatedAtAsc(
            ReviewTaskStatus status
    );

    List<ReviewTask> findBySubmitter_IdOrderByCreatedAtDesc(
            Long submitterId
    );

    boolean existsByTargetTypeAndTargetIdAndStatus(
            ReviewTargetType targetType,
            Long targetId,
            ReviewTaskStatus status
    );

    /**
     * 按审核状态统计审核任务数量。
     */
    long countByStatus(ReviewTaskStatus status);
}
