package com.autodm.service;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

@Service
public class OAuthStateService {

    private static final String STATE_KEY = "OAUTH_STATE";
    private static final String EXPIRY_KEY = "OAUTH_STATE_EXPIRY";
    private static final String USER_KEY = "OAUTH_STATE_USER";

    private final SecureRandom secureRandom = new SecureRandom();

    public String generateState(
            HttpSession session, String email) {

        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);

        String state = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        synchronized (session) {
            session.setAttribute(STATE_KEY, state);
            session.setAttribute(USER_KEY, email);
            session.setAttribute(
                    EXPIRY_KEY,
                    Instant.now().plusSeconds(600)
            );
        }

        return state;
    }

    public boolean validateState(
            HttpSession session,
            String receivedState,
            String email) {

        if (session == null || receivedState == null
                || email == null) {
            return false;
        }

        synchronized (session) {

            String savedState =
                    (String) session.getAttribute(STATE_KEY);

            String savedUser =
                    (String) session.getAttribute(USER_KEY);

            Instant expiry =
                    (Instant) session.getAttribute(EXPIRY_KEY);

            if (savedState == null || expiry == null
                    || !email.equals(savedUser)
                    || !Instant.now().isBefore(expiry)) {
                return false;
            }

            boolean valid = MessageDigest.isEqual(
                    savedState.getBytes(StandardCharsets.UTF_8),
                    receivedState.getBytes(StandardCharsets.UTF_8)
            );

            if (valid) {
                session.removeAttribute(STATE_KEY);
                session.removeAttribute(EXPIRY_KEY);
                session.removeAttribute(USER_KEY);
            }

            return valid;
        }
    }
}