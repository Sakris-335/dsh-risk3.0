package com.risk.dshr.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * 操作审计记录。
 *
 * 审计记录只允许新增，不允许通过 JPA 修改或删除。
 * operator 使用可空外键，以兼容未来系统级操作记录。
 */
@Entity
@Table(name = "audit_log")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operator_id")
    private SysUser operator;

    @Column(name = "action", length = 80, nullable = false)
    private String action;

    @Column(name = "target_type", length = 40)
    private String targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(name = "detail_summary", columnDefinition = "TEXT")
    private String detailSummary;

    @Column(name = "client_ip", length = 45)
    private String clientIp;

    @Column(
            name = "created_at",
            nullable = false,
            columnDefinition = "DATETIME"
    )
    private LocalDateTime createdAt;

    protected AuditLog() {
    }

    private AuditLog(
            SysUser operator,
            String action,
            String targetType,
            Long targetId,
            String detailSummary,
            String clientIp
    ) {
        this.operator = operator;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.detailSummary = detailSummary;
        this.clientIp = clientIp;
        this.createdAt = LocalDateTime.now();
    }

    public static AuditLog create(
            SysUser operator,
            String action,
            String targetType,
            Long targetId,
            String detailSummary,
            String clientIp
    ) {
        return new AuditLog(
                operator,
                action,
                targetType,
                targetId,
                detailSummary,
                clientIp
        );
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /**
     * 阻止通过 JPA 更新审计记录。
     */
    @PreUpdate
    protected void preventUpdate() {
        throw new IllegalStateException("审计记录不可修改");
    }

    /**
     * 阻止通过 JPA 删除审计记录。
     */
    @PreRemove
    protected void preventDelete() {
        throw new IllegalStateException("审计记录不可删除");
    }

    public Long getId() {
        return id;
    }

    public SysUser getOperator() {
        return operator;
    }

    public String getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public String getDetailSummary() {
        return detailSummary;
    }

    public String getClientIp() {
        return clientIp;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}