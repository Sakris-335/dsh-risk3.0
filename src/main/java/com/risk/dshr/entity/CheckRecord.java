package com.risk.dshr.entity;

import com.risk.dshr.entity.enums.CheckVerdict;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(
        name = "check_record",
        indexes = {
                @Index(name = "idx_check_record_user", columnList = "user_id"),
                @Index(name = "idx_check_record_created", columnList = "created_at")
        }
)
public class CheckRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private SysUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dsh_version_id", nullable = false)
    private DshVersion dshVersion;

    @Column(name = "plugin_count", nullable = false)
    private Integer pluginCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "verdict", nullable = false, length = 30)
    private CheckVerdict verdict;

    @Column(name = "parser_version", nullable = false, length = 40)
    private String parserVersion;

    @Column(name = "algorithm_version", nullable = false, length = 40)
    private String algorithmVersion;

    @Column(name = "input_snapshot", nullable = false, columnDefinition = "JSON")
    private String inputSnapshot;

    @Column(name = "constraint_snapshot", nullable = false, columnDefinition = "JSON")
    private String constraintSnapshot;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "checkRecord", cascade = CascadeType.PERSIST)
    private List<CheckItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "checkRecord", cascade = CascadeType.PERSIST)
    private List<CheckFinding> findings = new ArrayList<>();

    protected CheckRecord() {
    }

    public CheckRecord(
            SysUser user,
            DshVersion dshVersion,
            Integer pluginCount,
            CheckVerdict verdict,
            String parserVersion,
            String algorithmVersion,
            String inputSnapshot,
            String constraintSnapshot,
            Long durationMs
    ) {
        this.user = user;
        this.dshVersion = dshVersion;
        this.pluginCount = pluginCount;
        this.verdict = verdict;
        this.parserVersion = parserVersion;
        this.algorithmVersion = algorithmVersion;
        this.inputSnapshot = inputSnapshot;
        this.constraintSnapshot = constraintSnapshot;
        this.durationMs = durationMs;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void addItem(CheckItem item) {
        if (item == null) {
            throw new IllegalArgumentException("检查插件明细不能为空");
        }
        item.setCheckRecord(this);
        items.add(item);
    }

    public void addFinding(CheckFinding finding) {
        if (finding == null) {
            throw new IllegalArgumentException("检查发现不能为空");
        }
        finding.setCheckRecord(this);
        findings.add(finding);
    }

    public Long getId() {
        return id;
    }

    public SysUser getUser() {
        return user;
    }

    public DshVersion getDshVersion() {
        return dshVersion;
    }

    public Integer getPluginCount() {
        return pluginCount;
    }

    public CheckVerdict getVerdict() {
        return verdict;
    }

    public String getParserVersion() {
        return parserVersion;
    }

    public String getAlgorithmVersion() {
        return algorithmVersion;
    }

    public String getInputSnapshot() {
        return inputSnapshot;
    }

    public String getConstraintSnapshot() {
        return constraintSnapshot;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public List<CheckItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public List<CheckFinding> getFindings() {
        return Collections.unmodifiableList(findings);
    }
}