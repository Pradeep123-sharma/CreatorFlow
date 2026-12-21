package com.autodm.repository;

import com.autodm.entity.PaymentTransaction;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    @EntityGraph(attributePaths = {"activatedSubscription"})
    Optional<PaymentTransaction> findByMerchantTransactionId(String merchantTransactionId);

    Optional<PaymentTransaction> findByUser_IdAndIdempotencyKey(Long userId, String idempotencyKey);

    @EntityGraph(attributePaths = {"activatedSubscription"})
    Optional<PaymentTransaction> findByUser_EmailAndMerchantTransactionId(
            String email,
            String merchantTransactionId
    );

    @EntityGraph(attributePaths = {"activatedSubscription"})
    Page<PaymentTransaction> findByUser_EmailOrderByCreatedAtDesc(String email, Pageable pageable);

    boolean existsByUser_IdAndStatusIn(Long userId, Collection<PaymentStatus> statuses);

    Optional<PaymentTransaction> findFirstByUser_EmailAndStatusInOrderByCreatedAtDesc(
            String email,
            Collection<PaymentStatus> statuses
    );

    Optional<PaymentTransaction> findFirstByUser_IdAndStatusInOrderByCreatedAtDesc(
            Long userId,
            Collection<PaymentStatus> statuses
    );

    Optional<PaymentTransaction> findFirstByUser_IdAndStatusAndActivatedSubscriptionIsNullOrderByCreatedAtDesc(
            Long userId,
            PaymentStatus status
    );

    Optional<PaymentTransaction> findByProviderAndProviderTransactionReference(
            PaymentProvider provider,
            String providerTransactionReference
    );

    List<PaymentTransaction> findAllByUser_IdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"activatedSubscription"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p
            FROM PaymentTransaction p
            WHERE p.user.email = :email
              AND p.merchantTransactionId = :merchantTransactionId
            """)
    Optional<PaymentTransaction> findByUserEmailAndMerchantTransactionIdForUpdate(
            @Param("email") String email,
            @Param("merchantTransactionId") String merchantTransactionId
    );

    @EntityGraph(attributePaths = {"activatedSubscription"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentTransaction p WHERE p.id = :id")
    Optional<PaymentTransaction> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"activatedSubscription"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentTransaction p WHERE p.merchantTransactionId = :merchantTransactionId")
    Optional<PaymentTransaction> findByMerchantTransactionIdForUpdate(
            @Param("merchantTransactionId") String merchantTransactionId
    );

    @Query("""
            SELECT p
            FROM PaymentTransaction p
            WHERE p.provider = :provider
              AND p.status IN :statuses
              AND p.createdAt <= :createdBefore
            ORDER BY p.createdAt ASC
            """)
    List<PaymentTransaction> findReconciliationCandidates(
            @Param("provider") PaymentProvider provider,
            @Param("statuses") Collection<PaymentStatus> statuses,
            @Param("createdBefore") Instant createdBefore,
            Pageable pageable
    );
    Optional<PaymentTransaction> findByActivatedSubscription_Id(Long subscriptionId);

    @Query("""
            SELECT p
            FROM PaymentTransaction p
            WHERE p.status = :status
              AND p.activatedSubscription IS NULL
            ORDER BY p.createdAt ASC
            """)
    List<PaymentTransaction> findActivationCandidates(
            @Param("status") PaymentStatus status,
            Pageable pageable
    );
}
