package com.risk.dshr.repository;

import com.risk.dshr.entity.ConstraintConflictMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConstraintConflictMemberRepository
        extends JpaRepository<ConstraintConflictMember, Long> {

    List<ConstraintConflictMember> findByConflict_IdOrderByIdAsc(
            Long conflictId
    );

    long countByConflict_Id(Long conflictId);

    boolean existsByConflict_IdAndDependency_Id(
            Long conflictId,
            Long dependencyId
    );
}