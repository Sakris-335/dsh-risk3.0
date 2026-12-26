package com.risk.dshr.service;

import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class PluginCatalogService {

    private final SysUserRepository sysUserRepository;
    private final DshVersionRepository dshVersionRepository;
    private final PluginRepository pluginRepository;
    private final PluginVersionRepository pluginVersionRepository;

    public PluginCatalogService(
            SysUserRepository sysUserRepository,
            DshVersionRepository dshVersionRepository,
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository
    ) {
        this.sysUserRepository = sysUserRepository;
        this.dshVersionRepository = dshVersionRepository;
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
    }

    /**
     * 注册插件。
     *
     * 新插件统一进入 DRAFT 状态，
     * 后续通过审核流程决定是否发布。
     */
    @Transactional
    public Plugin registerPlugin(Long publisherId, Plugin plugin) {
        if (publisherId == null) {
            throw new IllegalArgumentException("Publisher ID must not be null.");
        }

        if (plugin == null) {
            throw new IllegalArgumentException("Plugin must not be null.");
        }

        validatePluginFields(plugin);

        SysUser publisher = sysUserRepository.findById(publisherId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Publisher does not exist.")
                );

        if (publisher.getStatus() != UserStatus.ACTIVE) {
            throw new IllegalStateException("Publisher account is disabled.");
        }

        if (publisher.getRole() != UserRole.PUBLISHER) {
            throw new IllegalStateException(
                    "Only publisher accounts can register plugins."
            );
        }

        boolean duplicate = pluginRepository.existsByRepoUrlNormAndName(
                plugin.getRepoUrlNorm(),
                plugin.getName()
        );

        if (duplicate) {
            throw new IllegalStateException(
                    "A plugin with the same normalized repository URL and name already exists."
            );
        }

        plugin.setPublisher(publisher);

        // 注册时不允许直接绕过审核发布。
        plugin.setStatus(PluginStatus.DRAFT);

        return pluginRepository.save(plugin);
    }

    /**
     * 登记插件版本。
     */
    @Transactional
    public PluginVersion registerPluginVersion(
            Long pluginId,
            PluginVersion pluginVersion
    ) {
        if (pluginId == null) {
            throw new IllegalArgumentException("Plugin ID must not be null.");
        }

        if (pluginVersion == null) {
            throw new IllegalArgumentException(
                    "Plugin version must not be null."
            );
        }

        if (pluginVersion.getVersion() == null
                || pluginVersion.getVersion().isBlank()) {
            throw new IllegalArgumentException(
                    "Plugin version number must not be blank."
            );
        }

        if (pluginVersion.getVersion().length() > 80) {
            throw new IllegalArgumentException(
                    "Plugin version number must not exceed 80 characters."
            );
        }

        Plugin plugin = pluginRepository.findById(pluginId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Plugin does not exist.")
                );

        if (plugin.getStatus() == PluginStatus.DELISTED) {
            throw new IllegalStateException(
                    "Cannot register a version for a delisted plugin."
            );
        }

        boolean duplicate =
                pluginVersionRepository.existsByPluginIdAndVersion(
                        pluginId,
                        pluginVersion.getVersion()
                );

        if (duplicate) {
            throw new IllegalStateException(
                    "The plugin version already exists."
            );
        }

        pluginVersion.setPlugin(plugin);

        // 新版本默认处于有效状态。
        pluginVersion.setStatus(PluginVersionStatus.ACTIVE);

        return pluginVersionRepository.save(pluginVersion);
    }

    /**
     * 根据 ID 查询插件。
     */
    public Plugin findPluginById(Long pluginId) {
        if (pluginId == null) {
            throw new IllegalArgumentException("Plugin ID must not be null.");
        }

        return pluginRepository.findById(pluginId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Plugin does not exist.")
                );
    }

    /**
     * 查询插件的所有版本。
     */
    public List<PluginVersion> findPluginVersions(Long pluginId) {
        if (pluginId == null) {
            throw new IllegalArgumentException("Plugin ID must not be null.");
        }

        if (!pluginRepository.existsById(pluginId)) {
            throw new IllegalArgumentException("Plugin does not exist.");
        }

        return pluginVersionRepository.findByPluginId(pluginId);
    }

    /**
     * 查询所有已发布插件。
     */
    public List<Plugin> findActivePlugins() {
        return pluginRepository.findByStatus(PluginStatus.PUBLISHED);
    }

    /**
     * 搜索已发布插件。
     */
    public List<Plugin> searchPublishedPlugins(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new IllegalArgumentException(
                    "Search keyword must not be blank."
            );
        }

        return pluginRepository
                .findByNameContainingIgnoreCaseAndStatus(
                        keyword.trim(),
                        PluginStatus.PUBLISHED
                );
    }

    /**
     * 查询指定插件的有效版本。
     */
    public List<PluginVersion> findActiveVersions(Long pluginId) {
        if (pluginId == null) {
            throw new IllegalArgumentException("Plugin ID must not be null.");
        }

        if (!pluginRepository.existsById(pluginId)) {
            throw new IllegalArgumentException("Plugin does not exist.");
        }

        return pluginVersionRepository.findByPluginIdAndStatus(
                pluginId,
                PluginVersionStatus.ACTIVE
        );
    }

    /**
     * 登记 DSH 宿主版本。
     *
     * 宿主版本由管理员维护，后续可增加角色权限控制。
     */
    @Transactional
    public DshVersion registerDshVersion(DshVersion dshVersion) {
        if (dshVersion == null) {
            throw new IllegalArgumentException(
                    "DSH version must not be null."
            );
        }

        if (dshVersion.getVersion() == null
                || dshVersion.getVersion().isBlank()) {
            throw new IllegalArgumentException(
                    "DSH version number must not be blank."
            );
        }

        if (dshVersion.getVersion().length() > 80) {
            throw new IllegalArgumentException(
                    "DSH version number must not exceed 80 characters."
            );
        }

        if (dshVersion.getChannel() == null) {
            throw new IllegalArgumentException(
                    "DSH version channel must not be null."
            );
        }

        if (dshVersionRepository.existsByVersion(dshVersion.getVersion())) {
            throw new IllegalStateException(
                    "The DSH version already exists."
            );
        }

        dshVersion.setStatus(DshVersionStatus.ACTIVE);

        return dshVersionRepository.save(dshVersion);
    }

    /**
     * 查询有效 DSH 版本。
     */
    public List<DshVersion> findActiveDshVersions() {
        return dshVersionRepository.findByStatus(
                DshVersionStatus.ACTIVE
        );
    }

    private void validatePluginFields(Plugin plugin) {
        validateRequiredText(
                plugin.getName(),
                "Plugin name",
                150
        );

        validateRequiredText(
                plugin.getRepoUrl(),
                "Repository URL",
                500
        );

        validateRequiredText(
                plugin.getRepoUrlNorm(),
                "Normalized repository URL",
                500
        );

        if (plugin.getAuthorPrefix() != null
                && plugin.getAuthorPrefix().length() > 100) {
            throw new IllegalArgumentException(
                    "Author prefix must not exceed 100 characters."
            );
        }

        if (plugin.getPackageName() != null
                && plugin.getPackageName().length() > 200) {
            throw new IllegalArgumentException(
                    "Package name must not exceed 200 characters."
            );
        }

        if (plugin.getSummary() != null
                && plugin.getSummary().length() > 500) {
            throw new IllegalArgumentException(
                    "Plugin summary must not exceed 500 characters."
            );
        }
    }

    private void validateRequiredText(
            String value,
            String fieldName,
            int maxLength
    ) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    fieldName + " must not be blank."
            );
        }

        if (value.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + " must not exceed "
                            + maxLength + " characters."
            );
        }
    }
}