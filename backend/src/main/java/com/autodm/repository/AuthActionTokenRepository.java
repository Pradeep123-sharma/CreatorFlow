package com.autodm.repository;

import com.autodm.entity.AuthActionToken;
import com.autodm.entity.AuthActionTokenType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface AuthActionTokenRepository extends JpaRepository<AuthActionToken, Long> {

    @Query("""
            SELECT t FROM AuthActionToken t
            JOIN FETCH t.user
            WHERE t.tokenHash = :tokenHash AND t.tokenType = :tokenType
            """)
    Optional<AuthActionToken> findByTokenHashAndTokenType(
            @Param("tokenHash") String tokenHash,
            @Param("tokenType") AuthActionTokenType tokenType
    );

    Optional<AuthActionToken> findTopByUserIdAndTokenTypeOrderByIdDesc(
            Long userId,
            AuthActionTokenType tokenType
    );

    @Modifying
    @Query("""
            UPDATE AuthActionToken t
            SET t.usedAt = :now
            WHERE t.user.id = :userId
              AND t.tokenType = :tokenType
              AND t.usedAt IS NULL
            """)
    int invalidateActiveTokens(
            @Param("userId") Long userId,
            @Param("tokenType") AuthActionTokenType tokenType,
            @Param("now") Instant now
    );

    @Modifying
    @Query("""
            UPDATE AuthActionToken t
            SET t.usedAt = :now
            WHERE t.id = :id
              AND t.usedAt IS NULL
              AND t.expiresAt > :now
            """)
    int markAsUsedIfValid(
            @Param("id") Long id,
            @Param("now") Instant now
    );
}
