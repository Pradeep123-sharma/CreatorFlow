package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.repository.InstagramAccountRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InstagramAccountResolverTest {

    @Test
    void shouldResolveMultipleEventsWithSingleBatchQuery() {
        var accountRepository = mock(InstagramAccountRepository.class);
        var resolver = new InstagramAccountResolver(accountRepository);

        var proj1 = projection("ig-1", 10L, 100L);
        var proj2 = projection("ig-2", 20L, 200L);

        when(accountRepository.findAccountIdsByIgUserIdIn(anyCollection()))
                .thenReturn(List.of(proj1, proj2));

        var events = List.of(
                new InstagramCommentEvent("ig-1", "c1", "hi", "u1", "user1", "m1", 1000L),
                new InstagramCommentEvent("ig-1", "c2", "link", "u2", "user2", "m1", 1001L),
                new InstagramCommentEvent("ig-2", "c3", "price", "u3", "user3", "m2", 1002L),
                new InstagramCommentEvent("ig-unknown", "c4", "hey", "u4", "user4", "m3", 1003L)
        );

        var resolved = resolver.resolveEvents(events);

        assertEquals(3, resolved.size());
        assertEquals(10L, resolved.get(0).accountId());
        assertEquals(100L, resolved.get(0).userId());
        assertEquals(20L, resolved.get(2).accountId());
        assertEquals(200L, resolved.get(2).userId());

        verify(accountRepository, times(1)).findAccountIdsByIgUserIdIn(anyCollection());
        verifyNoMoreInteractions(accountRepository);
    }

    @Test
    void shouldSkipRepositoryQueryWhenEventsEmpty() {
        var accountRepository = mock(InstagramAccountRepository.class);
        var resolver = new InstagramAccountResolver(accountRepository);

        assertTrue(resolver.resolveEvents(List.of()).isEmpty());
        verifyNoInteractions(accountRepository);
    }

    private static InstagramAccountRepository.AccountResolutionProjection projection(
            String igUserId, Long accountId, Long userId) {
        return new InstagramAccountRepository.AccountResolutionProjection() {
            @Override
            public String getIgUserId() {
                return igUserId;
            }

            @Override
            public Long getAccountId() {
                return accountId;
            }

            @Override
            public Long getUserId() {
                return userId;
            }
        };
    }
}
