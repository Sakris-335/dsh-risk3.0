package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.FindingSeverity;
import com.risk.dshr.entity.enums.FindingType;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "check_finding",
        indexes = {
                @Index(name = "idx_check_finding_record", columnList = "check_record_id"),
                @Index(name = "idx_check_finding_type", columnList = "finding_type")
        }
)
public class CheckFinding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "check_record_id", nullable = false)
    private CheckRecord checkRecord;

    @Enumerated(EnumType.STRING)
    @Column(name = "finding_type", nullable = false, length = 30)
    private FindingType findingType;

    @Column(name = "dependency_name", length = 200)
    private String dependencyName;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private FindingSeverity severity;

    @Column(name = "evidence_snapshot", columnDefinition = "JSON")
    private String evidenceSnapshot;

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CheckFinding() {
    }

    public CheckFinding(
            FindingType findingType,
            String dependencyName,
            FindingSeverity severity,
            String evidenceSnapshot,
            String message
    ) {
        this.findingType = findingType;
        this.dependencyName = dependencyName;
        this.severity = severity;
        this.evidenceSnapshot = evidenceSnapshot;
        this.message = message;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    void setCheckRecord(CheckRecord checkRecord) {
        this.checkRecord = checkRecord;
    }

    public Long getId() {
        return id;
    }

    public CheckRecord getCheckRecord() {
        return checkRecord;
    }

    public FindingType getFindingType() {
        return findingType;
    }

    public String getDependencyName() {
        return dependencyName;
    }

    public FindingSeverity getSeverity() {
        return severity;
    }

    public String getEvidenceSnapshot() {
        return evidenceSnapshot;
    }

    public String getMessage() {
        return message;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}