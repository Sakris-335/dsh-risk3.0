package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ConstraintConflictExtractionType;
import com.risk.dshr.entity.enums.ConstraintConflictStatus;
import com.risk.dshr.entity.enums.ConstraintConflictType;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "constraint_conflict",
        indexes = {
                @Index(
                        name = "idx_conflict_analysis_run",
                        columnList = "analysis_run_id"
                ),
                @Index(
                        name = "idx_conflict_dependency_status",
                        columnList = "dependency_name, status"
                ),
                @Index(
                        name = "idx_conflict_status_created",
                        columnList = "status, created_at"
                )
        }
)
public class ConstraintConflict {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_run_id", nullable = false)
    private AnalysisRun analysisRun;

    @Column(name = "dependency_name", nullable = false, length = 200)
    private String dependencyName;

    @Enumerated(EnumType.STRING)
    @Column(name = "conflict_type", nullable = false, length = 30)
    private ConstraintConflictType conflictType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ConstraintConflictStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "extraction_type", nullable = false, length = 30)
    private ConstraintConflictExtractionType extractionType;

    @Column(name = "member_count", nullable = false)
    private int memberCount;

    @Column(
            name = "evidence_snapshot",
            nullable = false,
            columnDefinition = "TEXT"
    )
    private String evidenceSnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private SysUser reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ConstraintConflict() {
    }

    public ConstraintConflict(
            AnalysisRun analysisRun,
            String dependencyName,
            ConstraintConflictType conflictType,
            ConstraintConflictExtractionType extractionType,
            int memberCount,
            String evidenceSnapshot
    ) {
        if (analysisRun == null) {
            throw new IllegalArgumentException("分析任务不能为空");
        }

        if (dependencyName == null || dependencyName.isBlank()) {
            throw new IllegalArgumentException("冲突依赖名称不能为空");
        }

        if (conflictType == null || extractionType == null) {
            throw new IllegalArgumentException("冲突类型和提取方式不能为空");
        }

        if (memberCount < 1) {
            throw new IllegalArgumentException("冲突成员数量至少为1");
        }

        if (evidenceSnapshot == null || evidenceSnapshot.isBlank()) {
            throw new IllegalArgumentException("冲突证据快照不能为空");
        }

        this.analysisRun = analysisRun;
        this.dependencyName = dependencyName.trim();
        this.conflictType = conflictType;
        this.extractionType = extractionType;
        this.memberCount = memberCount;
        this.evidenceSnapshot = evidenceSnapshot;
        this.status = ConstraintConflictStatus.PENDING;
        this.createdAt = LocalDateTime.now();
    }

    public void verify(SysUser reviewer) {
        requirePending();
        requireReviewer(reviewer);

        this.status = ConstraintConflictStatus.VERIFIED;
        this.reviewedBy = reviewer;
        this.reviewedAt = LocalDateTime.now();
    }

    public void reject(SysUser reviewer) {
        requirePending();
        requireReviewer(reviewer);

        this.status = ConstraintConflictStatus.REJECTED;
        this.reviewedBy = reviewer;
        this.reviewedAt = LocalDateTime.now();
    }

    /**
     * 当前候选证据不足。
     *
     * 保留 evidenceSnapshot，不允许覆盖原始分析证据。
     */
    public void markInsufficient(SysUser reviewer) {
        requirePending();
        requireReviewer(reviewer);

        this.status = ConstraintConflictStatus.INSUFFICIENT;
        this.reviewedBy = reviewer;
        this.reviewedAt = LocalDateTime.now();
    }

    public void revoke(SysUser reviewer) {
        if (status != ConstraintConflictStatus.VERIFIED) {
            throw new IllegalStateException(
                    "只有 VERIFIED 候选可以撤销"
            );
        }

        requireReviewer(reviewer);

        this.status = ConstraintConflictStatus.REVOKED;
        this.reviewedBy = reviewer;
        this.reviewedAt = LocalDateTime.now();
    }

    private void requirePending() {
        if (status != ConstraintConflictStatus.PENDING) {
            throw new IllegalStateException(
                    "只有 PENDING 候选可以审核"
            );
        }
    }

    private void requireReviewer(SysUser reviewer) {
        if (reviewer == null) {
            throw new IllegalArgumentException("审核人不能为空");
        }
    }

    public Long getId() {
        return id;
    }

    public AnalysisRun getAnalysisRun() {
        return analysisRun;
    }

    public String getDependencyName() {
        return dependencyName;
    }

    public ConstraintConflictType getConflictType() {
        return conflictType;
    }

    public ConstraintConflictStatus getStatus() {
        return status;
    }

    public ConstraintConflictExtractionType getExtractionType() {
        return extractionType;
    }

    public int getMemberCount() {
        return memberCount;
    }

    public String getEvidenceSnapshot() {
        return evidenceSnapshot;
    }

    public SysUser getReviewedBy() {
        return reviewedBy;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}