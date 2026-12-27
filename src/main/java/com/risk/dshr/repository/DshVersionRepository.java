package com.risk.dshr.repository;

import com.risk.dshr.entity.DshVersion;
import com.risk.dshr.entity.enums.DshVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DshVersionRepository
        extends JpaRepository<DshVersion, Long> {

    Optional<DshVersion> findByVersion(String version);

    boolean existsByVersion(String version);

    List<DshVersion> findByStatus(DshVersionStatus status);

    /**
     * 公开宿主版本列表。
     * 只查询指定状态，并按发布日期、版本号倒序。
     */
    List<DshVersion> findByStatusOrderByReleaseDateDescVersionDesc(
            DshVersionStatus status
    );

    /**
     * 管理员查看全部版本，包含已归档版本。
     */
    List<DshVersion> findAllByOrderByCreatedAtDesc();
}
