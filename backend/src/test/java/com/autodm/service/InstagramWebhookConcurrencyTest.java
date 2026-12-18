
package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.ResolvedCommentEvent;
import com.autodm.entity.User;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class InstagramWebhookConcurrencyTest {

    @Autowired
    private InstagramWebhookEventService eventService;

    @Autowired
    private InstagramWebhookEventRepository eventRepository;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InstagramAccountService accountService;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void verifyTestDatabase() throws SQLException {

        try (var connection = dataSource.getConnection()) {

            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Tests must run only on auto_dm_test or auto_dm_test_isolated"
            );
        }
    }

    @Test
    void shouldPreventConcurrentDuplicateEvents()
            throws Exception {

        String uniqueId = UUID.randomUUID().toString();

        String email =
                "concurrency-" + uniqueId + "@example.com";

        String igUserId = "ig-" + uniqueId;

        String commentId = "comment-" + uniqueId;

        User user = new User();

        user.setEmail(email);
        user.setPasswordHash("unused-test-password");

        user = userRepository.saveAndFlush(user);

        Long userId = user.getId();

        int threadCount = 10;

        ExecutorService executor =
                Executors.newFixedThreadPool(threadCount);

        CountDownLatch readyLatch =
                new CountDownLatch(threadCount);

        CountDownLatch startLatch =
                new CountDownLatch(1);

        try {

            accountService.saveAccount(
                    email,
                    igUserId,
                    "concurrency_test_account",
                    "dummy_test_access_token",
                    null
            );

            var account = accountRepository
                    .findByIgUserId(igUserId)
                    .orElseThrow();

            Long accountId = account.getId();

            var commentEvent = new InstagramCommentEvent(
                    igUserId,
                    commentId,
                    "LINK",
                    "commenter123",
                    "test_commenter",
                    "media123",
                    1796277600L
            );

            var resolvedEvent = new ResolvedCommentEvent(
                    accountId,
                    userId,
                    commentEvent
            );

            List<Future<Void>> futures =
                    new ArrayList<>();

            for (int i = 0; i < threadCount; i++) {

                futures.add(executor.submit(() -> {

                    readyLatch.countDown();

                    if (!startLatch.await(
                            10, TimeUnit.SECONDS)) {

                        throw new IllegalStateException(
                                "Start latch timed out"
                        );
                    }

                    eventService.storeEvents(
                            List.of(resolvedEvent)
                    );

                    return null;
                }));
            }

            assertTrue(
                    readyLatch.await(
                            10, TimeUnit.SECONDS
                    ),
                    "All worker threads must be ready"
            );


            startLatch.countDown();


            for (Future<Void> future : futures) {

                future.get(30, TimeUnit.SECONDS);
            }

            long savedEvents = eventRepository.findAll()
                    .stream()
                    .filter(event ->
                            commentId.equals(
                                    event.getCommentId()
                            )
                                    && igUserId.equals(
                                    event.getIgAccountId()
                            )
                    )
                    .count();

            assertEquals(
                    1L,
                    savedEvents,
                    "Concurrent duplicate events must "
                            + "create exactly one record"
            );

        } finally {

            startLatch.countDown();

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    30, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Worker threads did not terminate; "
                                + "test cleanup requires inspection"
                );
            }


            userRepository.deleteById(userId);

            userRepository.flush();
        }
    }
}
