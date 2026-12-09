package com.autodm.repository;

import com.autodm.entity.InstagramAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InstagramAccountRepository
        extends JpaRepository<InstagramAccount, Long> {

    List<InstagramAccount> findAllByUserId(Long userId);

    Optional<InstagramAccount> findByIgUserId(
            String igUserId);

    Optional<InstagramAccount> findByUserIdAndIgUserId(
            Long userId, String igUserId);

    long countByUserId(Long userId);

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
}