package com.risk.dshr.repository;

import com.risk.dshr.entity.HostVersionConfirmationRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HostVersionConfirmationRequestRepository
        extends JpaRepository<HostVersionConfirmationRequest, Long> {

    List<HostVersionConfirmationRequest>
    findByDshVersion_Id(Long dshVersionId);

    List<HostVersionConfirmationRequest>
    findByDshVersion_IdOrderByCreatedAtAsc(Long dshVersionId);

    List<HostVersionConfirmationRequest>
    findByPluginVersion_Plugin_Publisher_IdOrderByCreatedAtDesc(
            Long publisherId
    );

    Optional<HostVersionConfirmationRequest>
    findByIdAndPluginVersion_Plugin_Publisher_Id(
            Long id,
            Long publisherId
    );

    List<HostVersionConfirmationRequest>
    findAllByOrderByCreatedAtDesc();
}