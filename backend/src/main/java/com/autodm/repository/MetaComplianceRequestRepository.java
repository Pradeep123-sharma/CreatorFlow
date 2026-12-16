package com.autodm.repository;

import com.autodm.entity.MetaComplianceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MetaComplianceRequestRepository extends JpaRepository<MetaComplianceRequest, Long> {

    Optional<MetaComplianceRequest> findByConfirmationCode(String confirmationCode);

    @Query("""
            SELECT r
            FROM MetaComplianceRequest r
            WHERE (:requestType IS NULL OR r.requestType = :requestType)
            ORDER BY r.requestedAt DESC, r.id DESC
            """)
    Page<MetaComplianceRequest> findAdminRequests(
            @Param("requestType") String requestType,
            Pageable pageable
    );
}
