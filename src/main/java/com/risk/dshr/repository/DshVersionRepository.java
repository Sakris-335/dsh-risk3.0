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
}