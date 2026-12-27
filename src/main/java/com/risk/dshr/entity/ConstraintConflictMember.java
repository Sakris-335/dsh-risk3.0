package com.risk.dshr.entity;

import jakarta.persistence.*;

@Entity
@Table(
        name = "constraint_conflict_member",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_conflict_member_dependency",
                        columnNames = {"conflict_id", "dependency_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_conflict_member_conflict",
                        columnList = "conflict_id"
                ),
                @Index(
                        name = "idx_conflict_member_plugin_version",
                        columnList = "plugin_version_id"
                ),
                @Index(
                        name = "idx_conflict_member_dependency",
                        columnList = "dependency_id"
                )
        }
)
public class ConstraintConflictMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conflict_id", nullable = false)
    private ConstraintConflict conflict;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plugin_version_id", nullable = false)
    private PluginVersion pluginVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dependency_id", nullable = false)
    private PluginDependency dependency;

    /**
     * MUS 成员对应的原始表达式快照。
     *
     * 不依赖当前 plugin_dependency.raw_constraint，
     * 避免后续数据修改影响历史分析结果。
     */
    @Column(name = "raw_constraint_snapshot", nullable = false, length = 500)
    private String rawConstraintSnapshot;

    /**
     * 规范化约束快照。
     *
     * 可为空：例如旧数据规范化结果缺失时，
     * 该成员不能因此被错误地当作有效约束。
     */
    @Column(name = "normalized_snapshot", columnDefinition = "TEXT")
    private String normalizedSnapshot;

    protected ConstraintConflictMember() {
    }

    public ConstraintConflictMember(
            ConstraintConflict conflict,
            PluginVersion pluginVersion,
            PluginDependency dependency,
            String rawConstraintSnapshot,
            String normalizedSnapshot
    ) {
        if (conflict == null
                || pluginVersion == null
                || dependency == null) {
            throw new IllegalArgumentException("冲突成员关联对象不能为空");
        }

        if (rawConstraintSnapshot == null
                || rawConstraintSnapshot.isBlank()) {
            throw new IllegalArgumentException("原始约束快照不能为空");
        }

        if (!pluginVersion.getId().equals(
                dependency.getPluginVersion().getId())) {
            throw new IllegalArgumentException(
                    "插件版本与依赖声明不匹配"
            );
        }

        this.conflict = conflict;
        this.pluginVersion = pluginVersion;
        this.dependency = dependency;
        this.rawConstraintSnapshot = rawConstraintSnapshot;
        this.normalizedSnapshot = normalizedSnapshot;
    }

    public Long getId() {
        return id;
    }

    public ConstraintConflict getConflict() {
        return conflict;
    }

    public PluginVersion getPluginVersion() {
        return pluginVersion;
    }

    public PluginDependency getDependency() {
        return dependency;
    }

    public String getRawConstraintSnapshot() {
        return rawConstraintSnapshot;
    }

    public String getNormalizedSnapshot() {
        return normalizedSnapshot;
    }
}