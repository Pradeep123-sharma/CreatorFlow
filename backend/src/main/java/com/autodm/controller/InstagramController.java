package com.autodm.controller;

import com.autodm.dto.InstagramAccountResponse;
import com.autodm.dto.InstagramStatusResponse;
import com.autodm.service.InstagramAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.web.csrf.CsrfToken;

import java.security.Principal;
import java.time.Instant;
import java.util.Map;

import com.autodm.service.InstagramOAuthService;
import com.autodm.service.OAuthStateService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import java.net.URI;

import com.autodm.dto.ShortLivedTokenResponse;
import com.autodm.dto.LongLivedTokenResponse;
import com.autodm.dto.InstagramProfileResponse;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.RequestParam;


@RestController
@RequestMapping("/api/instagram")
@RequiredArgsConstructor
public class InstagramController {

    private final InstagramAccountService accountService;
    private final InstagramOAuthService oauthService;
    private final OAuthStateService stateService;

    @GetMapping("/status")
    public ResponseEntity<InstagramStatusResponse> status(
            Principal principal) {

        var accounts = accountService
                .getAccounts(principal.getName())
                .stream()
                .map(account -> new InstagramAccountResponse(
                        account.getIgUserId(),
                        account.getUsername(),
                        account.getTokenExpiresAt(),
                        !account.getTokenExpiresAt()
                                .isAfter(Instant.now())
                ))
                .toList();

        var response = new InstagramStatusResponse(
                !accounts.isEmpty(),
                accounts
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @DeleteMapping("/disconnect")
    public ResponseEntity<Map<String, String>> disconnect(
            Principal principal) {

        accountService.disconnect(principal.getName());

        return ResponseEntity.ok(
                Map.of("message",
                        "Instagram disconnected successfully")
        );
    }

    @GetMapping("/csrf")
    public ResponseEntity<CsrfToken> csrf(CsrfToken token) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(token);
    }

    @GetMapping("/connect")
    public ResponseEntity<Void> connect(
            Principal principal,
            HttpSession session) {

        String state = stateService.generateState(
                session,
                principal.getName()
        );

        String authorizationUrl =
                oauthService.buildAuthorizationUrl(state);

        return ResponseEntity
                .status(HttpStatus.FOUND)
                .location(URI.create(authorizationUrl))
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @GetMapping("/callback")
    public ResponseEntity<Map<String, Object>> callback(

            @RequestParam(required = false) String code,

            @RequestParam(required = false) String state,

            @RequestParam(required = false) String error,

            Principal principal,

            HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        // 1. Validate OAuth state
        if (principal == null || !stateService.validateState(
                session, state, principal.getName())) {

            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "connected", false,
                            "message", "Invalid or expired OAuth state"
                    ));
        }

        // 2. Handle authorization denial
        if (error != null || code == null || code.isBlank()) {

            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "connected", false,
                            "message", "Instagram authorization failed"
                    ));
        }

        try {

            // 3. Exchange authorization code
            ShortLivedTokenResponse shortToken =
                    oauthService.exchangeCodeForToken(code);

            // 4. Get long-lived access token
            LongLivedTokenResponse longToken =
                    oauthService.exchangeForLongLivedToken(
                            shortToken.accessToken()
                    );

            // 5. Calculate token expiry
            Instant expiresAt = Instant.now()
                    .plusSeconds(longToken.expiresIn());

            // 6. Fetch Instagram profile
            InstagramProfileResponse profile =
                    oauthService.fetchProfile(
                            longToken.accessToken()
                    );

            // 7. Encrypt and save account
            accountService.saveAccount(
                    principal.getName(),
                    profile.userId(),
                    profile.username(),
                    longToken.accessToken(),
                    expiresAt
            );

            // 8. Return success response
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "connected", true,
                            "message", "Instagram connected successfully",
                            "igUserId", profile.userId(),
                            "username", profile.username(),
                            "tokenExpiresAt", expiresAt
                    ));

        } catch (RuntimeException ex) {

            return ResponseEntity.internalServerError()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "connected", false,
                            "message", "Instagram connection failed"
                    ));
        }
    }
}