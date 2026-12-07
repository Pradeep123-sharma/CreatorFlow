package com.autodm.service;

import com.autodm.service.OAuthStateStore.PendingOAuthState;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

@Service
public class OAuthStateService {

    public record OAuthStateResolution(String email, String returnFrontendUrl) {
    }

    private static final String STATE_KEY = "OAUTH_STATE";
    private static final String EXPIRY_KEY = "OAUTH_STATE_EXPIRY";
    private static final String USER_KEY = "OAUTH_STATE_USER";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long STATE_TTL_SECONDS = 600L;

    private final SecureRandom secureRandom = new SecureRandom();
    private final SecretKeySpec hmacKey;
    private final OAuthStateStore stateStore;

    public OAuthStateService() {
        this("", new InMemoryOAuthStateStore());
    }

    public OAuthStateService(String encryptionKey) {
        this(encryptionKey, new InMemoryOAuthStateStore());
    }

    @Autowired
    public OAuthStateService(
            @Value("${app.encryption.key:}") String encryptionKey,
            OAuthStateStore stateStore
    ) {
        if (stateStore == null) {
            throw new IllegalArgumentException("OAuthStateStore is required");
        }
        this.hmacKey = deriveHmacKey(encryptionKey);
        this.stateStore = stateStore;
    }

    public String generateState(HttpSession session, String email) {
        return generateState(session, email, null);
    }

    public String generateState(HttpSession session, String email, String returnFrontendUrl) {
        String normalizedEmail = email == null ? "" : email;
        byte[] bytes = new byte[24];
        secureRandom.nextBytes(bytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        Instant expiry = Instant.ofEpochSecond(now.getEpochSecond() + STATE_TTL_SECONDS);
        String payload = nonce + "." + expiry.getEpochSecond();
        String signature = sign(payload + "|" + normalizedEmail);
        String state = payload + "." + signature;

        if (session != null) {
            synchronized (session) {
                session.setAttribute(STATE_KEY, state);
                session.setAttribute(USER_KEY, email);
                session.setAttribute(EXPIRY_KEY, expiry);
            }
        }

        stateStore.save(nonce, new PendingOAuthState(normalizedEmail, returnFrontendUrl, expiry));

        return state;
    }

    public boolean validateState(HttpSession session, String receivedState, String email) {
        if (session == null || receivedState == null || email == null) {
            return false;
        }
        return validateAndResolveState(session, receivedState, email).isPresent();
    }

    public Optional<OAuthStateResolution> validateAndResolveState(
            HttpSession session,
            String receivedState,
            String authenticatedEmail
    ) {
        if (receivedState == null || receivedState.isBlank()) {
            return Optional.empty();
        }

        String[] parts = receivedState.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }

        String nonce = parts[0];
        long expiryEpochSecond;
        try {
            expiryEpochSecond = Long.parseLong(parts[1]);
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }

        Instant now = Instant.now();
        if (now.getEpochSecond() >= expiryEpochSecond) {
            return Optional.empty();
        }

        Optional<PendingOAuthState> pendingOpt = stateStore.findActive(nonce, now);
        if (pendingOpt.isEmpty()) {
            return Optional.empty();
        }

        PendingOAuthState pending = pendingOpt.get();
        if (!now.isBefore(pending.expiry())) {
            return Optional.empty();
        }

        String resolvedEmail;
        if (authenticatedEmail != null) {
            if (!authenticatedEmail.equals(pending.email())
                    || !hasValidSignature(nonce, expiryEpochSecond, authenticatedEmail, parts[2])) {
                return Optional.empty();
            }

            if (session != null) {
                synchronized (session) {
                    String savedState = (String) session.getAttribute(STATE_KEY);
                    String savedUser = (String) session.getAttribute(USER_KEY);
                    Instant expiry = (Instant) session.getAttribute(EXPIRY_KEY);

                    if (savedState != null) {
                        if (expiry == null
                                || !authenticatedEmail.equals(savedUser)
                                || !now.isBefore(expiry)
                                || !MessageDigest.isEqual(
                                savedState.getBytes(StandardCharsets.UTF_8),
                                receivedState.getBytes(StandardCharsets.UTF_8))) {
                            return Optional.empty();
                        }
                        session.removeAttribute(STATE_KEY);
                        session.removeAttribute(EXPIRY_KEY);
                        session.removeAttribute(USER_KEY);
                    }
                }
            }
            resolvedEmail = authenticatedEmail;
        } else {
            if (pending.email() == null
                    || pending.email().isBlank()
                    || !hasValidSignature(nonce, expiryEpochSecond, pending.email(), parts[2])) {
                return Optional.empty();
            }
            resolvedEmail = pending.email();
        }

        if (!stateStore.markConsumed(nonce, now)) {
            return Optional.empty();
        }

        return Optional.of(new OAuthStateResolution(resolvedEmail, pending.returnFrontendUrl()));
    }

    private boolean hasValidSignature(
            String nonce,
            long expiryEpochSecond,
            String email,
            String receivedSignature
    ) {
        String expectedSig = sign(nonce + "." + expiryEpochSecond + "|" + email);
        return MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                receivedSignature.getBytes(StandardCharsets.UTF_8)
        );
    }

    private SecretKeySpec deriveHmacKey(String seed) {
        try {
            byte[] raw;
            if (seed != null && !seed.isBlank()) {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                raw = digest.digest(("autodm-oauth-state:" + seed).getBytes(StandardCharsets.UTF_8));
            } else {
                raw = new byte[32];
                secureRandom.nextBytes(raw);
            }
            return new SecretKeySpec(raw, HMAC_ALGORITHM);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(hmacKey);
            byte[] sig = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("OAuth state signing failed", ex);
        }
    }
}
