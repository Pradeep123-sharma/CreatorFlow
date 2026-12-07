package com.autodm.service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryOAuthStateStore implements OAuthStateStore {

    private static final int DEFAULT_MAX_ENTRIES = 20_000;

    private final int maxEntries;
    private final Map<String, PendingOAuthState> pendingStates = new ConcurrentHashMap<>();
    private final Map<String, Long> usedNonces = new ConcurrentHashMap<>();

    public InMemoryOAuthStateStore() {
        this(DEFAULT_MAX_ENTRIES);
    }

    public InMemoryOAuthStateStore(int maxEntries) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        this.maxEntries = maxEntries;
    }

    @Override
    public void save(String nonce, PendingOAuthState state) {
        Instant now = Instant.now();
        if (pendingStates.size() >= maxEntries) {
            pendingStates.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiry()));
        }
        pendingStates.put(nonce, state);
    }

    @Override
    public Optional<PendingOAuthState> findActive(String nonce, Instant now) {
        if (usedNonces.containsKey(nonce)) {
            return Optional.empty();
        }
        PendingOAuthState pending = pendingStates.get(nonce);
        if (pending == null || !now.isBefore(pending.expiry())) {
            return Optional.empty();
        }
        return Optional.of(pending);
    }

    @Override
    public boolean markConsumed(String nonce, Instant now) {
        PendingOAuthState pending = pendingStates.get(nonce);
        if (pending == null || !now.isBefore(pending.expiry())) {
            return false;
        }
        if (!pendingStates.remove(nonce, pending)) {
            return false;
        }
        long nowEpochSecond = now.getEpochSecond();
        if (usedNonces.size() >= maxEntries) {
            usedNonces.entrySet().removeIf(entry -> entry.getValue() <= nowEpochSecond);
        }
        usedNonces.put(nonce, pending.expiry().getEpochSecond());
        return true;
    }
}
