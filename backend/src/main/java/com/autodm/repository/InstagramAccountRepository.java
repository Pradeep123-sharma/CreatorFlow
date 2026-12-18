package com.autodm.repository;

import com.autodm.entity.InstagramAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InstagramAccountRepository
        extends JpaRepository<InstagramAccount, Long> {

    List<InstagramAccount> findAllByUserId(Long userId);

    List<InstagramAccount> findAllByUserIdOrderByIdAsc(Long userId);

    Optional<InstagramAccount> findByIgUserId(
            String igUserId);

    Optional<InstagramAccount> findByUserIdAndIgUserId(
            Long userId, String igUserId);

    Optional<InstagramAccount> findByIdAndUser_Id(
            Long id, Long userId);

    long countByUserId(Long userId);

    @EntityGraph(attributePaths = {"user"})
    @Query("""
            SELECT a
            FROM InstagramAccount a
            WHERE a.tokenExpiresAt IS NOT NULL
              AND a.tokenExpiresAt > :now
              AND a.tokenExpiresAt <= :refreshBefore
            ORDER BY a.tokenExpiresAt ASC
            """)
    List<InstagramAccount> findAccountsNeedingTokenRefresh(
            @Param("now") Instant now,
            @Param("refreshBefore") Instant refreshBefore
    );

    @EntityGraph(attributePaths = {"user"})
    @Query("""
            SELECT a
            FROM InstagramAccount a
            WHERE a.metaUserId = :metaUserId
               OR a.igUserId = :igUserId
            """)
    List<InstagramAccount> findAllByMetaUserIdOrIgUserId(
            @Param("metaUserId") String metaUserId,
            @Param("igUserId") String igUserId
    );

    @Query("""
            SELECT a.igUserId AS igUserId,
                   a.id AS accountId,
                   a.user.id AS userId
            FROM InstagramAccount a
            WHERE a.igUserId IN :igUserIds
            """)
    List<AccountResolutionProjection> findAccountIdsByIgUserIdIn(
            @Param("igUserIds") Collection<String> igUserIds
    );

    interface AccountResolutionProjection {
        String getIgUserId();
        Long getAccountId();
        Long getUserId();
    }

    long countByTokenExpiresAtIsNotNullAndTokenExpiresAtBefore(Instant cutoff);

    long countByTokenRefreshErrorIsNotNull();

    @Query("""
            SELECT a.user.id AS userId, COUNT(a) AS total
            FROM InstagramAccount a
            WHERE a.user.id IN :userIds
            GROUP BY a.user.id
            """)
    List<UserAccountCountProjection> countAccountsByUserIds(@Param("userIds") Collection<Long> userIds);

    interface UserAccountCountProjection {
        Long getUserId();
        long getTotal();
    }

    @EntityGraph(attributePaths = {"user"})
    @Query("""
            SELECT a
            FROM InstagramAccount a
            WHERE (:search IS NULL
                   OR LOWER(a.username) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR a.igUserId LIKE CONCAT(:search, '%')
                   OR LOWER(a.user.email) LIKE LOWER(CONCAT('%', :search, '%')))
              AND (
                    :health = 'ALL'
                    OR (:health = 'ERROR' AND a.tokenRefreshError IS NOT NULL)
                    OR (:health = 'EXPIRING' AND a.tokenExpiresAt IS NOT NULL AND a.tokenExpiresAt <= :expiringBefore)
                  )
            ORDER BY a.createdAt DESC, a.id DESC
            """)
    Page<InstagramAccount> findAdminAccounts(
            @Param("search") String search,
            @Param("health") String health,
            @Param("expiringBefore") Instant expiringBefore,
            Pageable pageable
    );
}