package com.risk.dshr.repository;

import com.risk.dshr.entity.CheckRecord;
import com.risk.dshr.entity.enums.CheckVerdict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CheckRecordRepository extends JpaRepository<CheckRecord, Long> {

    List<CheckRecord> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<CheckRecord> findByIdAndUserId(Long id, Long userId);

    Page<CheckRecord> findByUserId(Long userId, Pageable pageable);

    /**
     * 历史检查结论聚合统计。
     *
     * 只返回结论和数量，不查询用户、报告明细、
     * 输入快照或约束快照。
     */
    @Query("""
            SELECT c.verdict, COUNT(c)
            FROM CheckRecord c
            GROUP BY c.verdict
            ORDER BY c.verdict
            """)
    List<Object[]> countByVerdict();
}
