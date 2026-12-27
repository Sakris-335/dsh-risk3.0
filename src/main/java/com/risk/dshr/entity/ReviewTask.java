package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ReviewTargetType;
import com.risk.dshr.entity.enums.ReviewTaskStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "review_task",
        indexes = {
                @Index(
                        name = "idx_review_task_status_created",
                        columnList = "status, created_at"
                ),
                @Index(
                        name = "idx_review_task_status_created_id",
                        columnList = "status, created_at, id"
                ),
                @Index(
                        name = "idx_review_task_target_status_created",
                        columnList = "target_type, status, created_at, id"
                ),
                @Index(
                        name = "idx_review_task_target",
                        columnList = "target_type, target_id"
                ),
                @Index(
                        name = "uk_review_task_pending_target",
                        columnList = "target_type, pending_target_id",
                        unique = true
                )
        }
)
public class ReviewTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 30)
    private ReviewTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    /**
     * MySQL 生成列：
     * PENDING 时等于 target_id；
     * 非 PENDING 时为 NULL。
     *
     * 唯一索引保证同一目标最多有一条待审核任务。
     */
    @Column(
            name = "pending_target_id",
            insertable = false,
            updatable = false,
            columnDefinition = """
                    BIGINT GENERATED ALWAYS AS (
                        CASE
                            WHEN status = 'PENDING' THEN target_id
                            ELSE NULL
                        END
                    ) STORED
                    """
    )
    private Long pendingTargetId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submitter_id", nullable = false)
    private SysUser submitter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReviewTaskStatus status;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private SysUser reviewer;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        if (status == null) {
            status = ReviewTaskStatus.PENDING;
        }
    }

    public Long getId() {
        return id;
    }

    public ReviewTargetType getTargetType() {
        return targetType;
    }

    public void setTargetType(ReviewTargetType targetType) {
        this.targetType = targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public void setTargetId(Long targetId) {
        this.targetId = targetId;
    }

    public Long getPendingTargetId() {
        return pendingTargetId;
    }

    public SysUser getSubmitter() {
        return submitter;
    }

    public void setSubmitter(SysUser submitter) {
        this.submitter = submitter;
    }

    public ReviewTaskStatus getStatus() {
        return status;
    }

    public void setStatus(ReviewTaskStatus status) {
        this.status = status;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public SysUser getReviewer() {
        return reviewer;
    }

    public void setReviewer(SysUser reviewer) {
        this.reviewer = reviewer;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}