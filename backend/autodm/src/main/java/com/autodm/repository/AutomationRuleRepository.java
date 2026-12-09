package com.autodm.repository;

import com.autodm.entity.AutomationRule;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AutomationRuleRepository
        extends JpaRepository<AutomationRule, Long> {


    List<AutomationRule>
    findAllByInstagramAccount_User_IdOrderByPriorityAscIdAsc(
            Long userId
    );


    List<AutomationRule>
    findAllByInstagramAccount_IdAndInstagramAccount_User_IdOrderByPriorityAscIdAsc(
            Long instagramAccountId,
            Long userId
    );


    Optional<AutomationRule>
    findByIdAndInstagramAccount_User_Id(
            Long ruleId,
            Long userId
    );


    long countByInstagramAccount_Id(
            Long instagramAccountId
    );

    @Query("""
            SELECT COUNT(r) AS totalRules,
                   COALESCE(SUM(CASE WHEN r.active = true THEN 1 ELSE 0 END), 0) AS activeRules
            FROM AutomationRule r
            WHERE r.instagramAccount.user.id = :userId
            """)
    RuleCountProjection countRuleStatsByUserId(@Param("userId") Long userId);

    interface RuleCountProjection {
        long getTotalRules();
        long getActiveRules();
    }

    @Query("""
            SELECT rule
            FROM AutomationRule rule
            WHERE rule.instagramAccount.id = :accountId
              AND rule.instagramAccount.user.id = :userId
              AND rule.active = true
            ORDER BY rule.priority ASC, rule.id ASC
            """)
    List<AutomationRule> findActiveRulesForAccount(
            @Param("accountId") Long accountId,
            @Param("userId") Long userId
    );
}
