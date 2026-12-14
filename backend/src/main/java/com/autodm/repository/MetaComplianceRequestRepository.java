package com.autodm.repository;

import com.autodm.entity.MetaComplianceRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MetaComplianceRequestRepository extends JpaRepository<MetaComplianceRequest, Long> {

    Optional<MetaComplianceRequest> findByConfirmationCode(String confirmationCode);
}
