package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.PluginStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(
        name = "plugin",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_plugin_repo_name",
                        columnNames = {"repo_url_norm", "name"}
                )
        },
        indexes = {
                @Index(name = "idx_plugin_publisher", columnList = "publisher_id"),
                @Index(name = "idx_plugin_status", columnList = "status")
        }
)
public class Plugin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", length = 150, nullable = false)
    private String name;

    @Column(name = "author_prefix", length = 100)
    private String authorPrefix;

    @Column(name = "package_name", length = 200)
    private String packageName;

    @Column(name = "repo_url", length = 500, nullable = false)
    private String repoUrl;

    @Column(name = "repo_url_norm", length = 500, nullable = false)
    private String repoUrlNorm;

    @Column(name = "summary", length = 500)
    private String summary;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "publisher_id", nullable = false)
    private SysUser publisher;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private PluginStatus status;

    @Column(name = "created_at", nullable = false, columnDefinition = "DATETIME")
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false, columnDefinition = "DATETIME")
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "plugin", fetch = FetchType.LAZY)
    private List<PluginVersion> versions = new ArrayList<>();

    protected Plugin() {
    }

    public Plugin(
            String name,
            String authorPrefix,
            String packageName,
            String repoUrl,
            String repoUrlNorm,
            String summary,
            String description,
            PluginStatus status
    ) {
        this.name = name;
        this.authorPrefix = authorPrefix;
        this.packageName = packageName;
        this.repoUrl = repoUrl;
        this.repoUrlNorm = repoUrlNorm;
        this.summary = summary;
        this.description = description;
        this.status = status;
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
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void addVersion(PluginVersion version) {
        if (version == null) {
            throw new IllegalArgumentException("Plugin version must not be null.");
        }

        version.setPlugin(this);
        versions.add(version);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAuthorPrefix() {
        return authorPrefix;
    }

    public void setAuthorPrefix(String authorPrefix) {
        this.authorPrefix = authorPrefix;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public String getRepoUrl() {
        return repoUrl;
    }

    public void setRepoUrl(String repoUrl) {
        this.repoUrl = repoUrl;
    }

    public String getRepoUrlNorm() {
        return repoUrlNorm;
    }

    public void setRepoUrlNorm(String repoUrlNorm) {
        this.repoUrlNorm = repoUrlNorm;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public SysUser getPublisher() {
        return publisher;
    }

    public void setPublisher(SysUser publisher) {
        this.publisher = publisher;
    }

    public PluginStatus getStatus() {
        return status;
    }

    public void setStatus(PluginStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public List<PluginVersion> getVersions() {
        return Collections.unmodifiableList(versions);
    }
}