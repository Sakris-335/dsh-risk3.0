package com.risk.dshr.entity;

import jakarta.persistence.*;

@Entity
@Table(
        name = "check_item",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_check_item_record_plugin",
                        columnNames = {"check_record_id", "plugin_version_id"}
                )
        },
        indexes = {
                @Index(name = "idx_check_item_plugin", columnList = "plugin_version_id")
        }
)
public class CheckItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "check_record_id", nullable = false)
    private CheckRecord checkRecord;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plugin_version_id", nullable = false)
    private PluginVersion pluginVersion;

    protected CheckItem() {
    }

    public CheckItem(PluginVersion pluginVersion) {
        this.pluginVersion = pluginVersion;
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

    public PluginVersion getPluginVersion() {
        return pluginVersion;
    }
}