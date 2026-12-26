package com.risk.dshr.repository;

import com.risk.dshr.entity.CheckRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CheckRecordRepository extends JpaRepository<CheckRecord, Long> {

    List<CheckRecord> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<CheckRecord> findByIdAndUserId(Long id, Long userId);

    Page<CheckRecord> findByUserId(Long userId, Pageable pageable);
}
