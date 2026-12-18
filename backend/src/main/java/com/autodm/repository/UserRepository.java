package com.autodm.repository;

import com.autodm.entity.User;
import com.autodm.entity.UserRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface UserRepository
        extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :userId")
    Optional<User> findByIdForUpdate(@Param("userId") Long userId);

    boolean existsByEmail(String email);

    long countByEmailVerifiedTrue();

    long countBySuspendedTrue();

    long countByRole(UserRole role);

    long countByRoleAndSuspendedFalse(UserRole role);

    @Query("""
            SELECT u
            FROM User u
            WHERE (:search IS NULL OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')))
              AND (:role IS NULL OR u.role = :role)
              AND (:verified IS NULL OR u.emailVerified = :verified)
              AND (:suspended IS NULL OR u.suspended = :suspended)
            ORDER BY u.createdAt DESC, u.id DESC
            """)
    Page<User> findAdminUsers(
            @Param("search") String search,
            @Param("role") UserRole role,
            @Param("verified") Boolean verified,
            @Param("suspended") Boolean suspended,
            Pageable pageable
    );
}
