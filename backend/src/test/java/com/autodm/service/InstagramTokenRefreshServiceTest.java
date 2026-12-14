package com.autodm.service;

import com.autodm.dto.ShortLivedTokenResponse;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.User;
import com.autodm.repository.InstagramAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class InstagramTokenRefreshServiceTest {

    @Test
    void shouldRefreshLongLivedTokenOverFacebookGraphEndpoint() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(
                        "https://graph.facebook.com/v25.0/oauth/access_token?grant_type=fb_exchange_token&client_id=app-1&client_secret=sec-1&fb_exchange_token=old-tok"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"access_token\":\"new-tok\",\"token_type\":\"bearer\",\"expires_in\":5184000}",
                        MediaType.APPLICATION_JSON
                ));

        var oauth = new InstagramOAuthService("https://app.test/cb", "app-1", "sec-1", "cfg-1", builder.build());
        ShortLivedTokenResponse refreshed = oauth.refreshLongLivedToken("old-tok");

        assertEquals("new-tok", refreshed.accessToken());
        assertEquals(5184000L, refreshed.expiresIn());
        server.verify();
    }

    @Test
    void shouldRefreshExpiringAccountAndResetAlertState() {
        var accountRepo = mock(InstagramAccountRepository.class);
        var oauth = mock(InstagramOAuthService.class);
        var encryption = mock(EncryptionService.class);
        var mediaCache = mock(InstagramMediaCache.class);
        var templates = new EmailTemplateService("https://app.autodm.test");
        var emailService = mock(TransactionalEmailService.class);

        Instant now = Instant.parse("2026-12-10T03:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);

        User user = User.builder().id(1L).email("creator@example.com").build();
        InstagramAccount account = InstagramAccount.builder()
                .id(10L)
                .user(user)
                .igUserId("ig-10")
                .username("creator_a")
                .encryptedAccessToken("enc-old")
                .tokenExpiresAt(now.plus(7, ChronoUnit.DAYS))
                .tokenRefreshError("previous transient error")
                .expiryAlertSentForExpiry(now.plus(7, ChronoUnit.DAYS))
                .build();

        when(accountRepo.findAccountsNeedingTokenRefresh(now, now.plus(10, ChronoUnit.DAYS)))
                .thenReturn(List.of(account));
        when(encryption.decrypt("enc-old")).thenReturn("plain-old");
        when(oauth.refreshLongLivedToken("plain-old"))
                .thenReturn(new ShortLivedTokenResponse("plain-new", "bearer", 5184000L));
        when(encryption.encrypt("plain-new")).thenReturn("enc-new");

        var job = new InstagramTokenRefreshService(
                accountRepo, oauth, encryption, mediaCache, templates, emailService,
                true, 10, 5, "worker", fixedClock
        );
        job.refreshExpiringTokens();

        assertEquals("enc-new", account.getEncryptedAccessToken());
        assertEquals(now.plusSeconds(5184000L), account.getTokenExpiresAt());
        assertNull(account.getTokenRefreshError());
        assertNull(account.getExpiryAlertSentForExpiry());
        verify(accountRepo).save(account);
        verify(mediaCache).evictAccount(10L);
        verifyNoInteractions(emailService);
    }

    @Test
    void shouldEmailOnceWhenRefreshFailsWithinFiveDaysOfExpiry() {
        var accountRepo = mock(InstagramAccountRepository.class);
        var oauth = mock(InstagramOAuthService.class);
        var encryption = mock(EncryptionService.class);
        var mediaCache = mock(InstagramMediaCache.class);
        var templates = new EmailTemplateService("https://app.autodm.test");
        var emailService = mock(TransactionalEmailService.class);

        Instant now = Instant.parse("2026-12-10T03:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        Instant expiresIn4Days = now.plus(Duration.ofDays(4));
        Instant expiresIn8Days = now.plus(Duration.ofDays(8));

        User user = User.builder().id(1L).email("creator@example.com").build();
        InstagramAccount urgentAccount = InstagramAccount.builder()
                .id(10L)
                .user(user)
                .igUserId("ig-10")
                .username("urgent_creator")
                .encryptedAccessToken("enc-1")
                .tokenExpiresAt(expiresIn4Days)
                .build();
        InstagramAccount earlyAccount = InstagramAccount.builder()
                .id(11L)
                .user(user)
                .igUserId("ig-11")
                .username("early_creator")
                .encryptedAccessToken("enc-2")
                .tokenExpiresAt(expiresIn8Days)
                .build();

        when(accountRepo.findAccountsNeedingTokenRefresh(now, now.plus(10, ChronoUnit.DAYS)))
                .thenReturn(List.of(urgentAccount, earlyAccount));
        when(encryption.decrypt("enc-1")).thenReturn("tok-1");
        when(encryption.decrypt("enc-2")).thenReturn("tok-2");
        when(oauth.refreshLongLivedToken(anyString())).thenThrow(new IllegalStateException("Meta OAuth error"));
        when(emailService.send(any())).thenReturn(true);

        var job = new InstagramTokenRefreshService(
                accountRepo, oauth, encryption, mediaCache, templates, emailService,
                true, 10, 5, "all", fixedClock
        );

        job.refreshExpiringTokens();

        verify(emailService, times(1)).send(argThat(msg ->
                "creator@example.com".equals(msg.to())
                        && msg.subject().contains("@urgent_creator")
                        && msg.subject().contains("4 days left")
        ));
        assertEquals(expiresIn4Days, urgentAccount.getExpiryAlertSentForExpiry());
        assertNull(earlyAccount.getExpiryAlertSentForExpiry());

        // Second run on the same expiry cycle must not resend duplicate alert
        job.refreshExpiringTokens();
        verify(emailService, times(1)).send(any());
    }
}
