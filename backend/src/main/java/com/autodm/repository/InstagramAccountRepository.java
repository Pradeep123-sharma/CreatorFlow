package com.autodm.repository;

import com.autodm.entity.InstagramAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InstagramAccountRepository
        extends JpaRepository<InstagramAccount, Long> {

    List<InstagramAccount> findAllByUserId(Long userId);

    Optional<InstagramAccount> findByIgUserId(
            String igUserId);

    Optional<InstagramAccount> findByUserIdAndIgUserId(
            Long userId, String igUserId);

    boolean existsByUserId(Long userId);
}