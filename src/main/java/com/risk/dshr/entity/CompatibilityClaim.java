package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ClaimReviewStatus;
import com.risk.dshr.entity.enums.ClaimSourceType;
import com.risk.dshr.entity.enums.ClaimSupportStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "compatibility_claim",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_claim_plugin_version_dsh_version",
                        columnNames = {"plugin_version_id", "dsh_version_id"}
                )
        },
        indexes = {
                @Index(name = "idx_claim_dsh_version", columnList = "dsh_version_id"),
                @Index(name = "idx_claim_review_status", columnList = "review_status")
        }
)
public class CompatibilityClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plugin_version_id", nullable = false)
    private PluginVersion pluginVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dsh_version_id", nullable = false)
    private DshVersion dshVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "support_status", nullable = false, length = 20)
    private ClaimSupportStatus supportStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private ClaimSourceType sourceType;

    @Column(name = "evidence_url", length = 500)
    private String evidenceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private ClaimReviewStatus reviewStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private SysUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private SysUser reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (reviewStatus == null) {
            reviewStatus = ClaimReviewStatus.PENDING;
        }
        if (supportStatus == null) {
            supportStatus = ClaimSupportStatus.UNKNOWN;
        }
    }

    public Long getId() {
        return id;
    }

    public PluginVersion getPluginVersion() {
        return pluginVersion;
    }

    public void setPluginVersion(PluginVersion pluginVersion) {
        this.pluginVersion = pluginVersion;
    }

    public DshVersion getDshVersion() {
        return dshVersion;
    }

    public void setDshVersion(DshVersion dshVersion) {
        this.dshVersion = dshVersion;
    }

    public ClaimSupportStatus getSupportStatus() {
        return supportStatus;
    }

    public void setSupportStatus(ClaimSupportStatus supportStatus) {
        this.supportStatus = supportStatus;
    }

    public ClaimSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(ClaimSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getEvidenceUrl() {
        return evidenceUrl;
    }

    public void setEvidenceUrl(String evidenceUrl) {
        this.evidenceUrl = evidenceUrl;
    }

    public ClaimReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(ClaimReviewStatus reviewStatus) {
        this.reviewStatus = reviewStatus;
    }

    public SysUser getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(SysUser createdBy) {
        this.createdBy = createdBy;
    }

    public SysUser getReviewedBy() {
        return reviewedBy;
    }

    public void setReviewedBy(SysUser reviewedBy) {
        this.reviewedBy = reviewedBy;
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
}