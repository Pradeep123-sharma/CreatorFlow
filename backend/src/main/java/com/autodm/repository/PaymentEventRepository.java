package com.autodm.repository;

import com.autodm.entity.PaymentEvent;
import com.autodm.enums.PaymentEventProcessingStatus;
import com.autodm.enums.PaymentEventVerificationStatus;
import com.autodm.enums.PaymentProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {

    Optional<PaymentEvent> findByProviderAndProviderEventId(
            PaymentProvider provider,
            String providerEventId
    );

    List<PaymentEvent> findAllByPaymentTransaction_IdOrderByReceivedAtAsc(Long paymentTransactionId);

    List<PaymentEvent> findAllByProcessingStatusAndVerificationStatusOrderByReceivedAtAsc(
            PaymentEventProcessingStatus processingStatus,
            PaymentEventVerificationStatus verificationStatus
    );
}
