package com.risk.dshr.service.dto;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.PluginStatus;

import java.time.LocalDateTime;

/**
 * 管理员插件管理列表及操作结果。
 *
 * 不返回密码、密码哈希或其他认证信息。
 */
public record AdminPluginResponse(

        Long id,

        String name,

        String authorPrefix,

        String packageName,

        String repoUrl,

        String summary,

        Long publisherId,

        String publisherUsername,

        String publisherDisplayName,

        PluginStatus status,

        LocalDateTime createdAt,

        LocalDateTime updatedAt

) {

    public static AdminPluginResponse from(Plugin plugin) {
        SysUser publisher = plugin.getPublisher();

        return new AdminPluginResponse(
                plugin.getId(),
                plugin.getName(),
                plugin.getAuthorPrefix(),
                plugin.getPackageName(),
                plugin.getRepoUrl(),
                plugin.getSummary(),
                publisher == null ? null : publisher.getId(),
                publisher == null ? null : publisher.getUsername(),
                publisher == null ? null : publisher.getDisplayName(),
                plugin.getStatus(),
                plugin.getCreatedAt(),
                plugin.getUpdatedAt()
        );
    }
}
