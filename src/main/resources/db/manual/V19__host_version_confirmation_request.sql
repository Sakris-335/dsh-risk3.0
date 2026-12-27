-- ============================================================
-- V19：DSH 宿主版本重新确认请求
--
-- 每个 plugin_version + dsh_version 只允许一条请求。
--
-- PENDING   ：等待发布者响应
-- DEFERRED  ：发布者暂不确认，仍允许后续响应
-- RESPONDED ：发布者已明确支持或不支持
--
-- 明确响应后关联一条 CompatibilityClaim。
-- 该声明使用 RECONFIRM 来源，并进入既有审核流程。
-- ============================================================

CREATE TABLE host_version_confirmation_request
(
    id BIGINT NOT NULL AUTO_INCREMENT,

    plugin_version_id BIGINT NOT NULL,

    dsh_version_id BIGINT NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    response_status VARCHAR(20) NULL,

    response_note VARCHAR(1000) NULL,

    compatibility_claim_id BIGINT NULL,

    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at DATETIME NOT NULL
        DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    responded_at DATETIME NULL,

    PRIMARY KEY (id),

    CONSTRAINT uk_hvcr_plugin_dsh
        UNIQUE (plugin_version_id, dsh_version_id),

    CONSTRAINT uk_hvcr_claim
        UNIQUE (compatibility_claim_id),

    INDEX idx_hvcr_dsh_status
        (dsh_version_id, status),

    INDEX idx_hvcr_status_created
        (status, created_at),

    CONSTRAINT fk_hvcr_plugin_version
        FOREIGN KEY (plugin_version_id)
        REFERENCES plugin_version (id),

    CONSTRAINT fk_hvcr_dsh_version
        FOREIGN KEY (dsh_version_id)
        REFERENCES dsh_version (id),

    CONSTRAINT fk_hvcr_compatibility_claim
        FOREIGN KEY (compatibility_claim_id)
        REFERENCES compatibility_claim (id)

) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;


-- 检查表结构
SHOW CREATE TABLE host_version_confirmation_request;

-- 检查索引
SHOW INDEX FROM host_version_confirmation_request;
