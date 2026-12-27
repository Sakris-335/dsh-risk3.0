package com.risk.dshr.repository;

import com.risk.dshr.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface AuditLogRepository
        extends JpaRepository<AuditLog, Long> {

    /**
     * 按操作者、动作、对象编号和时间范围筛选审计记录。
     *
     * 所有筛选条件均可为空。
     */
    @Query("""
            select a
            from AuditLog a
            where (:operatorId is null
                   or a.operator.id = :operatorId)
              and (:action is null
                   or a.action = :action)
              and (:targetId is null
                   or a.targetId = :targetId)
              and (:targetType is null
                   or a.targetType = :targetType)
              and (:startTime is null
                   or a.createdAt >= :startTime)
              and (:endTime is null
                   or a.createdAt <= :endTime)
            """)
    Page<AuditLog> search(
            @Param("operatorId") Long operatorId,
            @Param("action") String action,
            @Param("targetId") Long targetId,
            @Param("targetType") String targetType,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            Pageable pageable
    );
}