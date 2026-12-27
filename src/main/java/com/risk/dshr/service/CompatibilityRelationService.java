package com.risk.dshr.service;

import com.risk.dshr.entity.CompatibilityRelation;
import com.risk.dshr.entity.PluginVersion;
import com.risk.dshr.entity.SysUser;
import com.risk.dshr.entity.enums.RelationSource;
import com.risk.dshr.entity.enums.RelationStatus;
import com.risk.dshr.entity.enums.RelationType;
import com.risk.dshr.entity.enums.UserRole;
import com.risk.dshr.entity.enums.UserStatus;
import com.risk.dshr.repository.CompatibilityRelationRepository;
import com.risk.dshr.repository.PluginVersionRepository;
import com.risk.dshr.repository.SysUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class CompatibilityRelationService {

    private final CompatibilityRelationRepository relationRepository;
    private final PluginVersionRepository pluginVersionRepository;
    private final SysUserRepository sysUserRepository;

    public CompatibilityRelationService(
            CompatibilityRelationRepository relationRepository,
            PluginVersionRepository pluginVersionRepository,
            SysUserRepository sysUserRepository
    ) {
        this.relationRepository = relationRepository;
        this.pluginVersionRepository = pluginVersionRepository;
        this.sysUserRepository = sysUserRepository;
    }

    /**
     * 登记人工关系，或修正原 INSUFFICIENT 人工关系。
     *
     * CONFLICT 是对称关系，统一按 ID 升序存储。
     * REQUIRES 是有方向的关系，保留用户提交顺序。
     */
    @Transactional
    public CompatibilityRelation registerRelation(
            Long publisherId,
            Long pluginVersionAId,
            Long pluginVersionBId,
            RelationType relationType,
            String description,
            String evidenceUrl
    ) {
        validateRelationInput(
                pluginVersionAId,
                pluginVersionBId,
                relationType,
                description,
                evidenceUrl
        );

        SysUser publisher = findUser(publisherId);
        validatePublisher(publisher);

        Long normalizedA = pluginVersionAId;
        Long normalizedB = pluginVersionBId;

        if (relationType == RelationType.CONFLICT
                && normalizedA > normalizedB) {
            normalizedA = pluginVersionBId;
            normalizedB = pluginVersionAId;
        }

        boolean exists =
                relationRepository
                        .existsByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
                                relationType,
                                normalizedA,
                                normalizedB
                        );

        if (exists) {
            Optional<CompatibilityRelation> existing =
                    relationRepository
                            .findByRelationTypeAndPluginVersionA_IdAndPluginVersionB_Id(
                                    relationType,
                                    normalizedA,
                                    normalizedB
                            );

            if (existing.isPresent()
                    && existing.get().getStatus()
                    == RelationStatus.INSUFFICIENT) {

                CompatibilityRelation oldRelation = existing.get();

                oldRelation.reviseAfterInsufficient(
                        normalizeOptionalText(description),
                        normalizeOptionalText(evidenceUrl),
                        publisher
                );

                return relationRepository.save(oldRelation);
            }

            throw new IllegalArgumentException(
                    "The same relation already exists."
            );
        }

        PluginVersion versionA = findPluginVersion(normalizedA);
        PluginVersion versionB = findPluginVersion(normalizedB);

        CompatibilityRelation relation = new CompatibilityRelation(
                relationType,
                versionA,
                versionB,
                normalizeOptionalText(description),
                normalizeOptionalText(evidenceUrl),
                RelationSource.MANUAL,
                RelationStatus.PENDING,
                publisher
        );

        return relationRepository.save(relation);
    }

    /**
     * 管理员审核关系。
     */
    @Transactional
    public CompatibilityRelation reviewRelation(
            Long adminId,
            Long relationId,
            RelationStatus targetStatus
    ) {
        SysUser admin = findUser(adminId);
        validateAdmin(admin);

        if (relationId == null) {
            throw new IllegalArgumentException(
                    "Relation ID must not be null."
            );
        }

        if (targetStatus != RelationStatus.VERIFIED
                && targetStatus != RelationStatus.REJECTED
                && targetStatus != RelationStatus.INSUFFICIENT) {
            throw new IllegalArgumentException(
                    "Target status must be VERIFIED, REJECTED or INSUFFICIENT."
            );
        }

        CompatibilityRelation relation = findRelation(relationId);
        relation.review(targetStatus, admin);

        return relationRepository.save(relation);
    }

    @Transactional
    public CompatibilityRelation revokeRelation(
            Long adminId,
            Long relationId
    ) {
        SysUser admin = findUser(adminId);
        validateAdmin(admin);

        if (relationId == null) {
            throw new IllegalArgumentException(
                    "Relation ID must not be null."
            );
        }

        CompatibilityRelation relation = findRelation(relationId);

        if (relation.getSource() != RelationSource.MANUAL) {
            throw new IllegalArgumentException(
                    "Only MANUAL source relations can be revoked."
            );
        }

        relation.revoke();

        return relationRepository.save(relation);
    }

    public List<CompatibilityRelation> findPendingRelations(
            Long adminId
    ) {
        SysUser admin = findUser(adminId);
        validateAdmin(admin);

        return relationRepository.findByStatusAndRelationType(
                RelationStatus.PENDING,
                RelationType.CONFLICT
        );
    }

    public List<CompatibilityRelation> findVerifiedRelations(
            Long adminId
    ) {
        SysUser admin = findUser(adminId);
        validateAdmin(admin);

        return relationRepository.findByStatusAndRelationType(
                RelationStatus.VERIFIED,
                RelationType.CONFLICT
        );
    }

    private void validateRelationInput(
            Long versionAId,
            Long versionBId,
            RelationType relationType,
            String description,
            String evidenceUrl
    ) {
        if (versionAId == null || versionBId == null) {
            throw new IllegalArgumentException(
                    "Both plugin version IDs are required."
            );
        }

        if (versionAId.equals(versionBId)) {
            throw new IllegalArgumentException(
                    "A plugin version cannot form a relation with itself."
            );
        }

        if (relationType == null) {
            throw new IllegalArgumentException(
                    "Relation type must not be null."
            );
        }

        if (description != null && description.length() > 5000) {
            throw new IllegalArgumentException(
                    "Description must not exceed 5000 characters."
            );
        }

        if (evidenceUrl != null && evidenceUrl.length() > 500) {
            throw new IllegalArgumentException(
                    "Evidence URL must not exceed 500 characters."
            );
        }
    }

    private SysUser findUser(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException(
                    "User ID must not be null."
            );
        }

        return sysUserRepository.findById(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException("User does not exist.")
                );
    }

    private PluginVersion findPluginVersion(Long versionId) {
        return pluginVersionRepository.findById(versionId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Plugin version does not exist: " + versionId
                        )
                );
    }

    private CompatibilityRelation findRelation(Long relationId) {
        return relationRepository.findById(relationId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Compatibility relation does not exist."
                        )
                );
    }

    private void validatePublisher(SysUser user) {
        if (user.getStatus() != UserStatus.ACTIVE
                || user.getRole() != UserRole.PUBLISHER) {
            throw new IllegalArgumentException(
                    "Only active publishers can register relations."
            );
        }
    }

    private void validateAdmin(SysUser user) {
        if (user.getStatus() != UserStatus.ACTIVE
                || user.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException(
                    "Only active administrators can perform this operation."
            );
        }
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}