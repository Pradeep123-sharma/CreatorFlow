package com.autodm.service;

import java.time.Instant;
import java.util.Optional;

public interface OAuthStateStore {

    record PendingOAuthState(String email, String returnFrontendUrl, Instant expiry) {
    }

    void save(String nonce, PendingOAuthState state);

    Optional<PendingOAuthState> findActive(String nonce, Instant now);

    boolean markConsumed(String nonce, Instant now);
}
