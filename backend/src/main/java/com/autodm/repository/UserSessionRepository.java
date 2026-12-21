package com.autodm.repository;

import com.autodm.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserSessionRepository extends JpaRepository<UserSession, Long> {

    Optional<UserSession> findBySessionIdHash(String sessionIdHash);

    List<UserSession> findAllByUser_IdAndRevokedAtIsNullAndSessionVersionOrderByLastActiveAtDesc(
            Long userId,
            long sessionVersion
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserSession s
            SET s.revokedAt = :now
            WHERE s.user.id = :userId AND s.revokedAt IS NULL
            """)
    int revokeAllForUser(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserSession s
            SET s.revokedAt = :now
            WHERE s.id = :sessionId AND s.user.id = :userId AND s.revokedAt IS NULL
            """)
    int revokeByIdAndUserId(
            @Param("sessionId") Long sessionId,
            @Param("userId") Long userId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM UserSession s WHERE s.user.id = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
