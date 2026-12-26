package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.DshVersionChannel;
import com.risk.dshr.entity.enums.DshVersionStatus;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "dsh_version",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_dsh_version_version",
                        columnNames = "version"
                )
        }
)
public class DshVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "version", length = 80, nullable = false)
    private String version;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", length = 20, nullable = false)
    private DshVersionChannel channel;

    @Column(name = "release_date")
    private LocalDate releaseDate;

    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private DshVersionStatus status;

    @Column(name = "created_at", nullable = false, columnDefinition = "DATETIME")
    private LocalDateTime createdAt;

    protected DshVersion() {
    }

    public DshVersion(
            String version,
            DshVersionChannel channel,
            LocalDate releaseDate,
            String sourceUrl,
            DshVersionStatus status
    ) {
        this.version = version;
        this.channel = channel;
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

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public DshVersionChannel getChannel() {
        return channel;
    }

    public void setChannel(DshVersionChannel channel) {
        this.channel = channel;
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

    public DshVersionStatus getStatus() {
        return status;
    }

    public void setStatus(DshVersionStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}