package com.risk.dshr.service;

import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.enums.DshVersionStatus;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.repository.DshVersionRepository;
import com.risk.dshr.security.CurrentUser;
import com.risk.dshr.service.dto.DshVersionCreateRequest;
import com.risk.dshr.service.dto.DshVersionResponse;
import com.risk.dshr.service.dto.DshVersionStatusRequest;
import com.risk.dshr.service.dto.DshVersionUpdateRequest;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class DshVersionService {

    private static final int MAX_VERSION_LENGTH = 80;
    private static final int MAX_SOURCE_URL_LENGTH = 500;

    private final DshVersionRepository dshVersionRepository;
    private final AuditLogService auditLogService;
    private final HostVersionConfirmationService confirmationService;

    public DshVersionService(
            DshVersionRepository dshVersionRepository,
            AuditLogService auditLogService,
            HostVersionConfirmationService confirmationService
    ) {
        this.dshVersionRepository = dshVersionRepository;
        this.auditLogService = auditLogService;
        this.confirmationService = confirmationService;
    }

    public List<DshVersionResponse> findPublicActiveVersions() {
        return dshVersionRepository
                .findByStatusOrderByReleaseDateDescVersionDesc(
                        DshVersionStatus.ACTIVE
                )
                .stream()
                .map(DshVersionResponse::from)
                .toList();
    }

    public List<DshVersionResponse> findAll(
            CurrentUser currentUser
    ) {
        requireAdmin(currentUser);

        return dshVersionRepository
                .findAllByOrderByCreatedAtDesc()
                .stream()
                .map(DshVersionResponse::from)
                .toList();
    }

    /**
     * 新增宿主版本与确认请求生成处于同一个事务。
     */
    @Transactional
    public DshVersionResponse create(
            CurrentUser currentUser,
            DshVersionCreateRequest request
    ) {
        requireAdmin(currentUser);

        if (request == null) {
            throw new IllegalArgumentException(
                    "宿主版本创建请求不能为空"
            );
        }

        if (request.channel() == null) {
            throw new IllegalArgumentException(
                    "发布渠道不能为空"
            );
        }

        String version = normalizeVersion(request.version());

        if (dshVersionRepository.existsByVersion(version)) {
            throw new IllegalArgumentException(
                    "DSH 宿主版本已存在：" + version
            );
        }

        String sourceUrl = normalizeSourceUrl(
                request.sourceUrl()
        );

        DshVersion entity = new DshVersion(
                version,
                request.channel(),
                request.releaseDate(),
                sourceUrl,
                DshVersionStatus.ACTIVE
        );

        DshVersion saved =
                dshVersionRepository.saveAndFlush(entity);

        /*
         * 关键联动：
         * 对全部已发布插件的 ACTIVE 版本生成幂等确认请求。
         *
         * confirmationService 使用 MANDATORY，
         * 必须加入当前 create() 事务。
         */
        confirmationService.generateForNewVersion(saved);

        auditLogService.record(
                currentUser,
                "DSH_VERSION.CREATE",
                "DSH_VERSION",
                saved.getId(),
                "新增 DSH 宿主版本：" + saved.getVersion()
                        + "，渠道：" + saved.getChannel()
        );

        return DshVersionResponse.from(saved);
    }

    @Transactional
    public DshVersionResponse update(
            CurrentUser currentUser,
            Long id,
            DshVersionUpdateRequest request
    ) {
        requireAdmin(currentUser);
        validateId(id);

        if (request == null) {
            throw new IllegalArgumentException(
                    "宿主版本更新请求不能为空"
            );
        }

        if (request.channel() == null) {
            throw new IllegalArgumentException(
                    "发布渠道不能为空"
            );
        }

        DshVersion entity = findEntity(id);

        entity.setChannel(request.channel());
        entity.setReleaseDate(request.releaseDate());
        entity.setSourceUrl(
                normalizeSourceUrl(request.sourceUrl())
        );

        DshVersion saved =
                dshVersionRepository.saveAndFlush(entity);

        auditLogService.record(
                currentUser,
                "DSH_VERSION.UPDATE",
                "DSH_VERSION",
                saved.getId(),
                "修改 DSH 宿主版本元数据：" + saved.getVersion()
        );

        return DshVersionResponse.from(saved);
    }

    @Transactional
    public DshVersionResponse changeStatus(
            CurrentUser currentUser,
            Long id,
            DshVersionStatusRequest request
    ) {
        requireAdmin(currentUser);
        validateId(id);

        if (request == null || request.status() == null) {
            throw new IllegalArgumentException(
                    "宿主版本状态不能为空"
            );
        }

        DshVersion entity = findEntity(id);

        DshVersionStatus oldStatus = entity.getStatus();
        DshVersionStatus newStatus = request.status();

        if (oldStatus == newStatus) {
            return DshVersionResponse.from(entity);
        }

        entity.setStatus(newStatus);

        DshVersion saved =
                dshVersionRepository.saveAndFlush(entity);

        auditLogService.record(
                currentUser,
                "DSH_VERSION.STATUS_CHANGE",
                "DSH_VERSION",
                saved.getId(),
                "宿主版本 " + saved.getVersion()
                        + " 状态由 " + oldStatus
                        + " 变更为 " + newStatus
        );

        return DshVersionResponse.from(saved);
    }

    private DshVersion findEntity(Long id) {
        return dshVersionRepository.findById(id)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "DSH 宿主版本不存在"
                        )
                );
    }

    private String normalizeVersion(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "DSH 版本号不能为空"
            );
        }

        String normalized = value.trim();

        if (normalized.length() > MAX_VERSION_LENGTH) {
            throw new IllegalArgumentException(
                    "DSH 版本号不能超过80个字符"
            );
        }

        return normalized;
    }

    private String normalizeSourceUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (normalized.length() > MAX_SOURCE_URL_LENGTH) {
            throw new IllegalArgumentException(
                    "来源链接不能超过500个字符"
            );
        }

        try {
            URI uri = new URI(normalized);
            String scheme = uri.getScheme();

            boolean validScheme =
                    scheme != null
                            && (
                            scheme.equalsIgnoreCase("http")
                                    || scheme.equalsIgnoreCase("https")
                    );

            if (!validScheme
                    || uri.getHost() == null
                    || uri.getUserInfo() != null) {
                throw new IllegalArgumentException(
                        "来源链接必须是有效的 HTTP/HTTPS 地址"
                );
            }

        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException(
                    "来源链接格式不正确"
            );
        }

        return normalized;
    }

    private void validateId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "宿主版本 ID 必须为正整数"
            );
        }
    }

    private void requireAdmin(CurrentUser currentUser) {
        if (currentUser == null
                || currentUser.userId() == null
                || currentUser.role() != UserRole.ADMIN) {
            throw new AccessDeniedException(
                    "需要管理员权限"
            );
        }
    }
}