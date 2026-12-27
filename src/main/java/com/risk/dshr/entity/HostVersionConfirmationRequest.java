package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.ClaimSupportStatus;
import com.risk.dshr.entity.enums.HostVersionConfirmationStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "host_version_confirmation_request",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_hvcr_plugin_dsh",
                        columnNames = {
                                "plugin_version_id",
                                "dsh_version_id"
                        }
                ),
                @UniqueConstraint(
                        name = "uk_hvcr_claim",
                        columnNames = "compatibility_claim_id"
                )
        },
        indexes = {
                @Index(
                        name = "idx_hvcr_dsh_status",
                        columnList = "dsh_version_id, status"
                ),
                @Index(
                        name = "idx_hvcr_status_created",
                        columnList = "status, created_at"
                )
        }
)
public class HostVersionConfirmationRequest {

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
    @Column(name = "status", nullable = false, length = 20)
    private HostVersionConfirmationStatus status;

    /**
     * 最终响应结论。
     *
     * DEFERRED 和 PENDING 状态下为 null。
     * RESPONDED 状态下只能为 SUPPORTED 或 UNSUPPORTED。
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "response_status", length = 20)
    private ClaimSupportStatus responseStatus;

    @Column(name = "response_note", length = 1000)
    private String responseNote;

    /**
     * 发布者明确响应支持/不支持后生成的兼容性声明。
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "compatibility_claim_id")
    private CompatibilityClaim compatibilityClaim;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * 最终支持/不支持响应时间。
     * DEFER 不设置该字段。
     */
    @Column(name = "responded_at")
    private LocalDateTime respondedAt;

    protected HostVersionConfirmationRequest() {
    }

    public HostVersionConfirmationRequest(
            PluginVersion pluginVersion,
            DshVersion dshVersion
    ) {
        this.pluginVersion = pluginVersion;
        this.dshVersion = dshVersion;
        this.status = HostVersionConfirmationStatus.PENDING;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }

        if (status == null) {
            status = HostVersionConfirmationStatus.PENDING;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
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

    public HostVersionConfirmationStatus getStatus() {
        return status;
    }

    public void setStatus(HostVersionConfirmationStatus status) {
        this.status = status;
    }

    public ClaimSupportStatus getResponseStatus() {
        return responseStatus;
    }

    public void setResponseStatus(ClaimSupportStatus responseStatus) {
        this.responseStatus = responseStatus;
    }

    public String getResponseNote() {
        return responseNote;
    }

    public void setResponseNote(String responseNote) {
        this.responseNote = responseNote;
    }

    public CompatibilityClaim getCompatibilityClaim() {
        return compatibilityClaim;
    }

    public void setCompatibilityClaim(
            CompatibilityClaim compatibilityClaim
    ) {
        this.compatibilityClaim = compatibilityClaim;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getRespondedAt() {
        return respondedAt;
    }

    public void setRespondedAt(LocalDateTime respondedAt) {
        this.respondedAt = respondedAt;
    }
}