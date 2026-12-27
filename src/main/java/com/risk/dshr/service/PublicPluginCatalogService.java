package com.risk.dshr.service;

import com.risk.dshr.entity.Plugin;
import com.risk.dshr.entity.PluginDependency;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.enums.PluginStatus;
import com.risk.dshr.entity.enums.PluginVersionStatus;
import com.risk.dshr.repository.PluginDependencyRepository;
import com.risk.dshr.repository.PluginRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.service.dto.PageResponse;
import com.risk.dshr.service.dto.PublicPluginDependencyResponse;
import com.risk.dshr.service.dto.PublicPluginDetailResponse;
import com.risk.dshr.service.dto.PublicPluginSummaryResponse;
import com.risk.dshr.service.dto.PublicPluginVersionResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class PublicPluginCatalogService {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final PluginRepository pluginRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final PluginDependencyRepository dependencyRepository;

    public PublicPluginCatalogService(
            PluginRepository pluginRepository,
            PluginVersionRepository pluginVersionRepository,
            PluginDependencyRepository dependencyRepository
    ) {
        this.pluginRepository = pluginRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.dependencyRepository = dependencyRepository;
    }

    /**
     * 公开插件分页检索。
     *
     * 只查询 PUBLISHED 插件主体。
     * 关键词为空时返回全部公开插件。
     */
    public PageResponse<PublicPluginSummaryResponse> search(
            String keyword,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("页码不能小于0");
        }

        int pageSize = size <= 0 ? DEFAULT_PAGE_SIZE : size;

        if (pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页最多查询50条记录");
        }

        Pageable pageable = PageRequest.of(
                page,
                pageSize,
                Sort.by(
                        Sort.Direction.DESC,
                        "updatedAt"
                )
        );

        String normalizedKeyword =
                keyword == null ? "" : keyword.trim();

        Page<Plugin> result;

        if (normalizedKeyword.isEmpty()) {
            result = pluginRepository.findByStatus(
                    PluginStatus.PUBLISHED,
                    pageable
            );
        } else {
            result = pluginRepository
                    .findByStatusAndNameContainingIgnoreCase(
                            PluginStatus.PUBLISHED,
                            normalizedKeyword,
                            pageable
                    );
        }

        return PageResponse.from(
                result,
                PublicPluginSummaryResponse::from
        );
    }

    /**
     * 查询公开插件详情及其 ACTIVE 版本和依赖声明。
     *
     * DRAFT、PENDING、REJECTED、DELISTED 插件统一返回不存在。
     */
    public PublicPluginDetailResponse findDetail(Long pluginId) {
        validateId(pluginId);

        Plugin plugin = findPublishedPlugin(pluginId);

        List<PluginVersion> versions =
                pluginVersionRepository.findByPluginIdAndStatus(
                        pluginId,
                        PluginVersionStatus.ACTIVE
                );

        List<Long> versionIds = versions.stream()
                .map(PluginVersion::getId)
                .toList();

        List<PluginDependency> dependencies =
                versionIds.isEmpty()
                        ? Collections.emptyList()
                        : dependencyRepository.findByPluginVersion_IdIn(
                                versionIds
                        );

        Map<Long, List<PublicPluginDependencyResponse>> dependencyMap =
                dependencies.stream()
                        .map(PublicPluginDependencyResponse::from)
                        .collect(Collectors.groupingBy(
                                PublicPluginDependencyResponse::pluginVersionId
                        ));

        List<PublicPluginVersionResponse> versionResponses =
                versions.stream()
                        .map(version ->
                                PublicPluginVersionResponse.from(
                                        version,
                                        dependencyMap.getOrDefault(
                                                version.getId(),
                                                Collections.emptyList()
                                        )
                                )
                        )
                        .toList();

        return PublicPluginDetailResponse.from(
                plugin,
                versionResponses
        );
    }

    /**
     * 单独查询插件所有 ACTIVE 版本的依赖声明。
     */
    public List<PublicPluginDependencyResponse> findDependencies(
            Long pluginId
    ) {
        validateId(pluginId);

        findPublishedPlugin(pluginId);

        List<PluginVersion> versions =
                pluginVersionRepository.findByPluginIdAndStatus(
                        pluginId,
                        PluginVersionStatus.ACTIVE
                );

        if (versions.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> versionIds = versions.stream()
                .map(PluginVersion::getId)
                .toList();

        return dependencyRepository.findByPluginVersion_IdIn(versionIds)
                .stream()
                .map(PublicPluginDependencyResponse::from)
                .toList();
    }

    private Plugin findPublishedPlugin(Long pluginId) {
        return pluginRepository.findByIdAndStatus(
                        pluginId,
                        PluginStatus.PUBLISHED
                )
                .orElseThrow(() ->
                        new EntityNotFoundException("公开插件不存在")
                );
    }

    private void validateId(Long pluginId) {
        if (pluginId == null || pluginId <= 0) {
            throw new IllegalArgumentException("插件ID必须为正整数");
        }
    }
}