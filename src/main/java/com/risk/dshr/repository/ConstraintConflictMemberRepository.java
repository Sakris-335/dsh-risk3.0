package com.risk.dshr.repository;

import com.risk.dshr.entity.ConstraintConflictMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConstraintConflictMemberRepository
        extends JpaRepository<ConstraintConflictMember, Long> {

    List<ConstraintConflictMember> findByConflict_IdOrderByIdAsc(
            Long conflictId
    );

    @Query("""
            SELECT m
            FROM ConstraintConflictMember m
            JOIN FETCH m.pluginVersion pv
            JOIN FETCH pv.plugin p
            JOIN FETCH m.dependency d
            WHERE m.conflict.id = :conflictId
            ORDER BY m.id ASC
            """)
    List<ConstraintConflictMember> findDetailsByConflictId(
            @Param("conflictId") Long conflictId
    );

    long countByConflict_Id(Long conflictId);

    boolean existsByConflict_IdAndDependency_Id(
            Long conflictId,
            Long dependencyId
    );
}