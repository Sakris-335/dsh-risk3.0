package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.DependencyParseStatus;
import com.risk.dshr.entity.enums.DependencySourceType;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "plugin_dependency",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_dependency_plugin_version_name",
                        columnNames = {"plugin_version_id", "dependency_name"}
                )
        },
        indexes = {
                @Index(name = "idx_dependency_name", columnList = "dependency_name"),
                @Index(name = "idx_dependency_plugin_version", columnList = "plugin_version_id"),
                @Index(name = "idx_dependency_parse_status", columnList = "parse_status")
        }
)
public class PluginDependency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plugin_version_id", nullable = false)
    private PluginVersion pluginVersion;

    @Column(name = "dependency_name", nullable = false, length = 200)
    private String dependencyName;

    @Column(name = "raw_constraint", nullable = false, length = 500)
    private String rawConstraint;

    @Column(name = "normalized_constraint", columnDefinition = "TEXT")
    private String normalizedConstraint;

    @Enumerated(EnumType.STRING)
    @Column(name = "parse_status", nullable = false, length = 20)
    private DependencyParseStatus parseStatus;

    @Column(name = "parser_version", length = 40)
    private String parserVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private DependencySourceType sourceType;

    @Column(name = "evidence_url", length = 500)
    private String evidenceUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (parseStatus == null) {
            parseStatus = DependencyParseStatus.UNKNOWN;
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

    public String getDependencyName() {
        return dependencyName;
    }

    public void setDependencyName(String dependencyName) {
        this.dependencyName = dependencyName;
    }

    public String getRawConstraint() {
        return rawConstraint;
    }

    public void setRawConstraint(String rawConstraint) {
        this.rawConstraint = rawConstraint;
    }

    public String getNormalizedConstraint() {
        return normalizedConstraint;
    }

    public void setNormalizedConstraint(String normalizedConstraint) {
        this.normalizedConstraint = normalizedConstraint;
    }

    public DependencyParseStatus getParseStatus() {
        return parseStatus;
    }

    public void setParseStatus(DependencyParseStatus parseStatus) {
        this.parseStatus = parseStatus;
    }

    public String getParserVersion() {
        return parserVersion;
    }

    public void setParserVersion(String parserVersion) {
        this.parserVersion = parserVersion;
    }

    public DependencySourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(DependencySourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getEvidenceUrl() {
        return evidenceUrl;
    }

    public void setEvidenceUrl(String evidenceUrl) {
        this.evidenceUrl = evidenceUrl;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}