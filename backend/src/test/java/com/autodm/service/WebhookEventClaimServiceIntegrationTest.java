package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.ResolvedCommentEvent;
import com.autodm.entity.User;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class WebhookEventClaimServiceIntegrationTest {

    @Autowired
    private WebhookEventClaimService claimService;

    @Autowired
    private InstagramWebhookEventService eventService;

    @Autowired
    private InstagramWebhookEventRepository eventRepository;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private InstagramAccountService accountService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    private Long userId;
    private boolean safeDatabase;

    @BeforeEach
    void verifyTestDatabase() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Tests must run only on auto_dm_test or auto_dm_test_isolated");
            safeDatabase = true;
        }
    }

    @AfterEach
    void cleanup() {
        if (safeDatabase && userId != null) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    @Test
    void shouldClaimDistinctEventsAcrossConcurrentWorkersWithoutOverlap() throws Exception {
        String uniqueId = UUID.randomUUID().toString();
        String email = "claim-test-" + uniqueId + "@example.com";
        String igUserId = "178414" + uniqueId.replaceAll("[^0-9]", "");

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash("unused-test-password");
        user = userRepository.saveAndFlush(user);
        userId = user.getId();

        accountService.saveAccount(email, igUserId, "claim_test_account", "dummy_test_token", null);
        var account = accountRepository.findByIgUserId(igUserId).orElseThrow();

        int totalEvents = 6;
        List<ResolvedCommentEvent> batch = new ArrayList<>();
        for (int i = 0; i < totalEvents; i++) {
            var comment = new InstagramCommentEvent(
                    igUserId,
                    "comment-" + uniqueId + "-" + i,
                    "LINK",
                    "commenter-" + i,
                    "user_" + i,
                    "media-1",
                    1796277600L
            );
            batch.add(new ResolvedCommentEvent(account.getId(), userId, comment));
        }
        eventService.storeEvents(batch);

        List<Long> seededIds = jdbcTemplate.queryForList(
                "SELECT id FROM instagram_webhook_events WHERE user_id = ? ORDER BY id ASC",
                Long.class,
                userId
        );
        assertEquals(totalEvents, seededIds.size());


        int threadCount = 3;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<List<Long>>> futures = new ArrayList<>();

        try {
            for (int t = 0; t < threadCount; t++) {
                final String workerId = "test-worker-" + t;
                futures.add(executor.submit(() -> {
                    readyLatch.countDown();
                    assertTrue(startLatch.await(5, TimeUnit.SECONDS));
                    return claimService.claimPendingBatch(2, 120, workerId);
                }));
            }

            assertTrue(readyLatch.await(5, TimeUnit.SECONDS));
            startLatch.countDown();

            List<Long> allClaimed = new ArrayList<>();
            for (Future<List<Long>> future : futures) {
                allClaimed.addAll(future.get(10, TimeUnit.SECONDS));
            }

            Set<Long> uniqueClaimed = new HashSet<>(allClaimed);
            assertEquals(allClaimed.size(), uniqueClaimed.size(), "Workers must never claim overlapping events");
            assertEquals(totalEvents, uniqueClaimed.size());


            List<Long> secondPass = claimService.claimPendingBatch(10, 120, "test-worker-after");
            for (Long seededId : seededIds) {
                assertFalse(secondPass.contains(seededId), "Leased event must not be reclaimed before lease expiry");
            }
        } finally {
            executor.shutdownNow();
            eventRepository.flush();
        }
    }
}
