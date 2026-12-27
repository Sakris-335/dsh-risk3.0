package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "compatibility_relation",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_compatibility_relation_pair",
                        columnNames = {
                                "relation_type",
                                "plugin_version_a_id",
                                "plugin_version_b_id"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_relation_status_type",
                        columnList = "status, relation_type"
                ),
                @Index(
                        name = "idx_relation_version_a",
                        columnList = "plugin_version_a_id"
                ),
                @Index(
                        name = "idx_relation_version_b",
                        columnList = "plugin_version_b_id"
                )
        }
)
public class CompatibilityRelation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "relation_type", length = 20, nullable = false)
    private RelationType relationType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plugin_version_a_id", nullable = false)
    private PluginVersion pluginVersionA;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plugin_version_b_id", nullable = false)
    private PluginVersion pluginVersionB;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "evidence_url", length = 500)
    private String evidenceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 20, nullable = false)
    private RelationSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private RelationStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private SysUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private SysUser reviewedBy;

    @Column(name = "reviewed_at", columnDefinition = "DATETIME")
    private LocalDateTime reviewedAt;

    @Column(
            name = "created_at",
            nullable = false,
            columnDefinition = "DATETIME"
    )
    private LocalDateTime createdAt;

    protected CompatibilityRelation() {
    }

    public CompatibilityRelation(
            RelationType relationType,
            PluginVersion pluginVersionA,
            PluginVersion pluginVersionB,
            String description,
            String evidenceUrl,
            RelationSource source,
            RelationStatus status,
            SysUser createdBy
    ) {
        this.relationType = relationType;
        this.pluginVersionA = pluginVersionA;
        this.pluginVersionB = pluginVersionB;
        this.description = description;
        this.evidenceUrl = evidenceUrl;
        this.source = source;
        this.status = status;
        this.createdBy = createdBy;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /**
     * 完成审核。
     */
    public void review(
            RelationStatus targetStatus,
            SysUser reviewer
    ) {
        if (status != RelationStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending relations can be reviewed."
            );
        }

        if (targetStatus != RelationStatus.VERIFIED
                && targetStatus != RelationStatus.REJECTED
                && targetStatus != RelationStatus.INSUFFICIENT) {
            throw new IllegalArgumentException(
                    "Review status must be VERIFIED, REJECTED or INSUFFICIENT."
            );
        }

        if (reviewer == null) {
            throw new IllegalArgumentException(
                    "Reviewer must not be null."
            );
        }

        this.status = targetStatus;
        this.reviewedBy = reviewer;
        this.reviewedAt = LocalDateTime.now();
    }

    /**
     * 原提交者修正审核不足的人工关系。
     *
     * 不创建新关系，保留原关系 ID 和创建时间。
     */
    public void reviseAfterInsufficient(
            String newDescription,
            String newEvidenceUrl,
            SysUser publisher
    ) {
        if (source != RelationSource.MANUAL) {
            throw new IllegalStateException(
                    "Only MANUAL source relations can be revised."
            );
        }

        if (status != RelationStatus.INSUFFICIENT) {
            throw new IllegalStateException(
                    "Only INSUFFICIENT relations can be revised."
            );
        }

        if (publisher == null
                || createdBy == null
                || !createdBy.getId().equals(publisher.getId())) {
            throw new IllegalArgumentException(
                    "Only the original publisher can revise this relation."
            );
        }

        this.description = normalizeOptional(newDescription);
        this.evidenceUrl = normalizeOptional(newEvidenceUrl);
        this.status = RelationStatus.PENDING;
        this.reviewedBy = null;
        this.reviewedAt = null;
    }

    /**
     * 撤销已审核通过的人工关系。
     */
    public void revoke() {
        if (source != RelationSource.MANUAL) {
            throw new IllegalStateException(
                    "Only MANUAL source relations can be revoked."
            );
        }

        if (status != RelationStatus.VERIFIED) {
            throw new IllegalStateException(
                    "Only verified relations can be revoked."
            );
        }

        this.status = RelationStatus.REVOKED;
    }

    public Long getId() {
        return id;
    }

    public RelationType getRelationType() {
        return relationType;
    }

    public PluginVersion getPluginVersionA() {
        return pluginVersionA;
    }

    public PluginVersion getPluginVersionB() {
        return pluginVersionB;
    }

    public String getDescription() {
        return description;
    }

    public String getEvidenceUrl() {
        return evidenceUrl;
    }

    public RelationSource getSource() {
        return source;
    }

    public RelationStatus getStatus() {
        return status;
    }

    public SysUser getCreatedBy() {
        return createdBy;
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

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}