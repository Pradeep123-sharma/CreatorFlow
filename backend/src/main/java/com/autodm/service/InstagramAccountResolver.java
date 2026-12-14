package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.ResolvedCommentEvent;
import com.autodm.repository.InstagramAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InstagramAccountResolver {

    private final InstagramAccountRepository accountRepository;

    @Transactional(readOnly = true)
    public List<ResolvedCommentEvent> resolveEvents(List<InstagramCommentEvent> events) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }

        Set<String> igAccountIds = events.stream()
                .map(InstagramCommentEvent::igAccountId)
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toSet());

        if (igAccountIds.isEmpty()) {
            return List.of();
        }

        Map<String, InstagramAccountRepository.AccountResolutionProjection> accountsByIgUserId =
                accountRepository.findAccountIdsByIgUserIdIn(igAccountIds).stream()
                        .collect(Collectors.toMap(
                                InstagramAccountRepository.AccountResolutionProjection::getIgUserId,
                                Function.identity(),
                                (existing, duplicate) -> existing
                        ));

        List<ResolvedCommentEvent> resolvedEvents = new ArrayList<>(events.size());
        for (InstagramCommentEvent event : events) {
            var account = accountsByIgUserId.get(event.igAccountId());
            if (account != null) {
                resolvedEvents.add(new ResolvedCommentEvent(
                        account.getAccountId(),
                        account.getUserId(),
                        event
                ));
            }
        }

        return List.copyOf(resolvedEvents);
    }
}
