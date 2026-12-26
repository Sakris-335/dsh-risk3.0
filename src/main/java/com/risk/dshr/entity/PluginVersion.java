package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.PluginVersionStatus;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "plugin_version",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_plugin_version_plugin_version",
                        columnNames = {"plugin_id", "version"}
                )
        },
        indexes = {
                @Index(name = "idx_plugin_version_plugin", columnList = "plugin_id"),
                @Index(name = "idx_plugin_version_status", columnList = "status")
        }
)
public class PluginVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plugin_id", nullable = false)
    private Plugin plugin;

    @Column(name = "version", length = 80, nullable = false)
    private String version;

    @Column(name = "package_version", length = 80)
    private String packageVersion;

    @Column(name = "release_notes", columnDefinition = "TEXT")
    private String releaseNotes;

    @Column(name = "release_date")
    private LocalDate releaseDate;

    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private PluginVersionStatus status;

    @Column(name = "created_at", nullable = false, columnDefinition = "DATETIME")
    private LocalDateTime createdAt;

    protected PluginVersion() {
    }

    public PluginVersion(
            String version,
            String packageVersion,
            String releaseNotes,
            LocalDate releaseDate,
            String sourceUrl,
            PluginVersionStatus status
    ) {
        this.version = version;
        this.packageVersion = packageVersion;
        this.releaseNotes = releaseNotes;
        this.releaseDate = releaseDate;
        this.sourceUrl = sourceUrl;
        this.status = status;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Plugin getPlugin() {
        return plugin;
    }

    public void setPlugin(Plugin plugin) {
        this.plugin = plugin;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getPackageVersion() {
        return packageVersion;
    }

    public void setPackageVersion(String packageVersion) {
        this.packageVersion = packageVersion;
    }

    public String getReleaseNotes() {
        return releaseNotes;
    }

    public void setReleaseNotes(String releaseNotes) {
        this.releaseNotes = releaseNotes;
    }

    public LocalDate getReleaseDate() {
        return releaseDate;
    }

    public void setReleaseDate(LocalDate releaseDate) {
        this.releaseDate = releaseDate;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public PluginVersionStatus getStatus() {
        return status;
    }

    public void setStatus(PluginVersionStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}