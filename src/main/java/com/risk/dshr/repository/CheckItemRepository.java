package com.risk.dshr.repository;

import com.risk.dshr.entity.CheckItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CheckItemRepository
        extends JpaRepository<CheckItem, Long> {

    List<CheckItem> findByCheckRecordId(Long checkRecordId);

    boolean existsByCheckRecordIdAndPluginVersionId(
            Long checkRecordId,
            Long pluginVersionId
    );
}