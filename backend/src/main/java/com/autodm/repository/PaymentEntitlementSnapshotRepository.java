package com.autodm.repository;

import com.autodm.entity.PaymentEntitlementSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentEntitlementSnapshotRepository
        extends JpaRepository<PaymentEntitlementSnapshot, Long> {

    List<PaymentEntitlementSnapshot> findAllByPaymentTransaction_IdOrderByEntitlementKeyAsc(
            Long paymentTransactionId
    );

    Optional<PaymentEntitlementSnapshot> findByPaymentTransaction_IdAndEntitlementKey(
            Long paymentTransactionId,
            String entitlementKey
    );
}
