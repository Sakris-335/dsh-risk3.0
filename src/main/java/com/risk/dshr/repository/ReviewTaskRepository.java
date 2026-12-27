package com.risk.dshr.repository;

import com.risk.dshr.entity.ReviewTask;
import com.risk.dshr.entity.enums.ReviewTargetType;
import com.risk.dshr.entity.enums.ReviewTaskStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewTaskRepository
        extends JpaRepository<ReviewTask, Long> {

    /**
     * 保留原待审核列表查询。
     *
     * 不改变现有 /admin/reviews 的返回结构和排序行为。
     */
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

    long countByStatus(ReviewTaskStatus status);

    /**
     * 管理员审核历史分页查询。
     *
     * 所有筛选项均可为空：
     * - status：审核状态
     * - targetType：目标类型
     * - targetId：目标 ID
     * - submitterKeyword：提交人用户名模糊匹配
     *
     * 排序由 Pageable 指定，Service 使用 createdAt DESC、id DESC。
     */
    @Query(
            value = """
                    select t
                    from ReviewTask t
                    join t.submitter s
                    where (:status is null or t.status = :status)
                      and (:targetType is null
                           or t.targetType = :targetType)
                      and (:targetId is null
                           or t.targetId = :targetId)
                      and (:submitterKeyword is null
                           or lower(s.username) like
                              lower(concat('%', :submitterKeyword, '%')))
                    """,
            countQuery = """
                    select count(t)
                    from ReviewTask t
                    join t.submitter s
                    where (:status is null or t.status = :status)
                      and (:targetType is null
                           or t.targetType = :targetType)
                      and (:targetId is null
                           or t.targetId = :targetId)
                      and (:submitterKeyword is null
                           or lower(s.username) like
                              lower(concat('%', :submitterKeyword, '%')))
                    """
    )
    Page<ReviewTask> search(
            @Param("status") ReviewTaskStatus status,
            @Param("targetType") ReviewTargetType targetType,
            @Param("targetId") Long targetId,
            @Param("submitterKeyword") String submitterKeyword,
            Pageable pageable
    );
}