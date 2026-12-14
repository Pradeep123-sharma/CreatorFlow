package com.autodm.repository;

import com.autodm.entity.MessageDelivery;
import com.autodm.enums.MessageDeliveryStatus;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MessageDeliveryRepositoryTest {

    @Autowired
    private MessageDeliveryRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String igAccountId;

    @BeforeEach
    void setUp() throws SQLException {

        try (var connection = dataSource.getConnection()) {

            assertEquals(
                    "auto_dm_test",
                    connection.getCatalog(),
                    "Tests must run only on auto_dm_test"
            );
        }

        igAccountId = UUID.randomUUID().toString();
    }

    private MessageDelivery createDelivery(
            String accountId,
            String commentId
    ) {

        return MessageDelivery.builder()
                .igAccountId(accountId)
                .commentId(commentId)
                .replyMessage("Test private reply")
                .build();
    }


    @Test
    void shouldSaveMessageDelivery() {

        var delivery = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-1")
        );

        assertNotNull(delivery.getId());

        entityManager.refresh(delivery);

        assertNotNull(delivery.getCreatedAt());
        assertNotNull(delivery.getUpdatedAt());

        assertEquals(
                "Test private reply",
                delivery.getReplyMessage()
        );
    }


    @Test
    void shouldHavePendingStatusByDefault() {

        var delivery = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-2")
        );

        assertEquals(
                MessageDeliveryStatus.PENDING,
                delivery.getStatus()
        );
    }


    @Test
    void shouldHaveZeroAttemptsByDefault() {

        var delivery = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-3")
        );

        assertEquals(0, delivery.getAttemptCount());
    }


    @Test
    void shouldDetectExistingDelivery() {

        repository.saveAndFlush(
                createDelivery(igAccountId, "comment-4")
        );

        assertTrue(
                repository.existsByIgAccountIdAndCommentId(
                        igAccountId,
                        "comment-4"
                )
        );
    }


    @Test
    void shouldReturnFalseForMissingDelivery() {

        assertFalse(
                repository.existsByIgAccountIdAndCommentId(
                        igAccountId,
                        "missing-comment"
                )
        );
    }


    @Test
    void shouldFindDeliveryByAccountAndComment() {

        var saved = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-6")
        );

        var result =
                repository.findByIgAccountIdAndCommentId(
                        igAccountId,
                        "comment-6"
                );

        assertTrue(result.isPresent());

        assertEquals(
                saved.getId(),
                result.get().getId()
        );
    }


    @Test
    void shouldRejectDuplicateDelivery() {

        repository.saveAndFlush(
                createDelivery(igAccountId, "comment-7")
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(
                        createDelivery(
                                igAccountId,
                                "comment-7"
                        )
                )
        );
    }


    @Test
    void shouldAllowDifferentCommentsForSameAccount() {

        var first = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-8a")
        );

        var second = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-8b")
        );

        assertNotEquals(first.getId(), second.getId());
    }


    @Test
    void shouldAllowSameCommentIdForDifferentAccounts() {

        var first = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-9")
        );

        var second = repository.saveAndFlush(
                createDelivery(
                        UUID.randomUUID().toString(),
                        "comment-9"
                )
        );

        assertNotEquals(first.getId(), second.getId());
    }


    @Test
    void shouldPreventCrossCustomerAccess() {

        Long ownerId = createUser();
        Long otherUserId = createUser();

        var delivery = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-10")
        );

        jdbcTemplate.update(
                "UPDATE message_deliveries SET user_id = ? WHERE id = ?",
                ownerId,
                delivery.getId()
        );

        entityManager.clear();

        assertTrue(
                repository.findByIdAndUser_Id(
                        delivery.getId(),
                        ownerId
                ).isPresent()
        );

        assertTrue(
                repository.findByIdAndUser_Id(
                        delivery.getId(),
                        otherUserId
                ).isEmpty()
        );
    }


    @Test
    void shouldPreserveDeliveryAfterRuleDeletion() {

        Long userId = createUser();

        jdbcTemplate.update(
                """
                INSERT INTO instagram_accounts
                (user_id, ig_user_id, username,
                 encrypted_access_token)
                VALUES (?, ?, ?, ?)
                """,
                userId,
                igAccountId,
                "test_account",
                "dummy-encrypted-token"
        );

        Long accountId = jdbcTemplate.queryForObject(
                """
                SELECT id FROM instagram_accounts
                WHERE ig_user_id = ?
                """,
                Long.class,
                igAccountId
        );

        jdbcTemplate.update(
                """
                INSERT INTO automation_rules
                (instagram_account_id, name)
                VALUES (?, ?)
                """,
                accountId,
                "Test Rule"
        );

        Long ruleId = jdbcTemplate.queryForObject(
                """
                SELECT id FROM automation_rules
                WHERE instagram_account_id = ?
                """,
                Long.class,
                accountId
        );

        jdbcTemplate.update(
                """
                INSERT INTO automation_keywords
                (automation_rule_id, keyword)
                VALUES (?, ?)
                """,
                ruleId,
                "LINK"
        );

        jdbcTemplate.update(
                """
                INSERT INTO automation_reply_variants
                (automation_rule_id, reply_message)
                VALUES (?, ?)
                """,
                ruleId,
                "Test private reply"
        );

        Long variantId = jdbcTemplate.queryForObject(
                """
                SELECT id FROM automation_reply_variants
                WHERE automation_rule_id = ?
                """,
                Long.class,
                ruleId
        );

        var delivery = repository.saveAndFlush(
                createDelivery(igAccountId, "comment-11")
        );

        jdbcTemplate.update(
                """
                UPDATE message_deliveries
                SET user_id = ?,
                    instagram_account_id = ?,
                    automation_rule_id = ?,
                    reply_variant_id = ?
                WHERE id = ?
                """,
                userId,
                accountId,
                ruleId,
                variantId,
                delivery.getId()
        );

        jdbcTemplate.update(
                "DELETE FROM automation_rules WHERE id = ?",
                ruleId
        );

        entityManager.clear();

        var preserved = repository.findById(
                delivery.getId()
        ).orElseThrow();

        assertNull(preserved.getAutomationRule());
        assertNull(preserved.getReplyVariant());

        assertEquals(
                "Test private reply",
                preserved.getReplyMessage()
        );

        assertEquals(
                "comment-11",
                preserved.getCommentId()
        );
    }

    private Long createUser() {

        String email =
                UUID.randomUUID() + "@example.com";

        jdbcTemplate.update(
                """
                INSERT INTO users (email, password_hash)
                VALUES (?, ?)
                """,
                email,
                "dummy-password-hash"
        );

        return jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?",
                Long.class,
                email
        );
    }
}
