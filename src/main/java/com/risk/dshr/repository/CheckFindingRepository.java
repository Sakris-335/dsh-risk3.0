package com.risk.dshr.repository;

import com.risk.dshr.entity.CheckFinding;
import com.risk.dshr.entity.enums.FindingType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CheckFindingRepository
        extends JpaRepository<CheckFinding, Long> {

    List<CheckFinding> findByCheckRecordId(Long checkRecordId);

    List<CheckFinding> findByCheckRecordIdAndFindingType(
            Long checkRecordId,
            FindingType findingType
    );
}