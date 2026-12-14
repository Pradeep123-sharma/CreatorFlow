package com.autodm.service;

import com.autodm.controller.MetaComplianceController;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.MetaComplianceRequest;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.MetaComplianceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MetaComplianceTest {

    private static final String APP_SECRET = "super-secret-meta-key";

    private static String buildSignedRequest(String jsonPayload, String secret) throws Exception {
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(jsonPayload.getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] sig = mac.doFinal(encodedPayload.getBytes(StandardCharsets.UTF_8));
        String encodedSig = Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
        return encodedSig + "." + encodedPayload;
    }

    @Test
    void shouldVerifyValidSignedRequestAndRejectTamperedPayload() throws Exception {
        var signedRequestService = new MetaSignedRequestService(APP_SECRET, JsonMapper.builder().build());

        String valid = buildSignedRequest(
                "{\"algorithm\":\"HMAC-SHA256\",\"issued_at\":1733800000,\"user_id\":\"987654321\"}",
                APP_SECRET
        );
        var parsed = signedRequestService.parseAndVerify(valid);
        assertEquals("987654321", parsed.userId());
        assertEquals(1733800000L, parsed.issuedAt());

        String wrongSecret = buildSignedRequest(
                "{\"algorithm\":\"HMAC-SHA256\",\"user_id\":\"987654321\"}",
                "wrong-secret"
        );
        assertThrows(IllegalArgumentException.class, () -> signedRequestService.parseAndVerify(wrongSecret));
        assertThrows(IllegalArgumentException.class, () -> signedRequestService.parseAndVerify("bad.format.extra"));
    }

    @Test
    void shouldDeauthorizeAndDeleteDataOnValidMetaCallbacks() throws Exception {
        var signedRequestService = new MetaSignedRequestService(APP_SECRET, JsonMapper.builder().build());
        var accountRepo = mock(InstagramAccountRepository.class);
        var complianceRepo = mock(MetaComplianceRequestRepository.class);
        var ruleCache = mock(AutomationRuleCache.class);
        var mediaCache = mock(InstagramMediaCache.class);
        var jdbc = mock(JdbcTemplate.class);

        InstagramAccount account = InstagramAccount.builder()
                .id(42L)
                .igUserId("ig-42")
                .metaUserId("meta-99")
                .username("creator_x")
                .build();
        when(accountRepo.findAllByMetaUserIdOrIgUserId("meta-99", "meta-99"))
                .thenReturn(List.of(account));
        when(complianceRepo.save(any(MetaComplianceRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        var complianceService = new MetaComplianceService(
                signedRequestService, accountRepo, complianceRepo, ruleCache, mediaCache, jdbc
        );
        var controller = new MetaComplianceController(complianceService, "https://autodm.example.com");

        String signed = buildSignedRequest(
                "{\"algorithm\":\"HMAC-SHA256\",\"issued_at\":1733800000,\"user_id\":\"meta-99\"}",
                APP_SECRET
        );

        var deauthResponse = controller.deauthorize(signed);
        assertEquals(HttpStatus.OK, deauthResponse.getStatusCode());
        assertNotNull(deauthResponse.getBody());
        assertEquals(true, deauthResponse.getBody().get("success"));
        verify(accountRepo, times(1)).deleteAll(List.of(account));
        verify(ruleCache, times(1)).evict(42L);
        verify(mediaCache, times(1)).evictAccount(42L);

        var request = new MockHttpServletRequest();
        var deletionResponse = controller.dataDeletion(signed, request);
        assertEquals(HttpStatus.OK, deletionResponse.getStatusCode());
        assertNotNull(deletionResponse.getBody());
        String code = (String) deletionResponse.getBody().get("confirmation_code");
        assertNotNull(code);
        assertTrue(code.startsWith("del_"));
        assertEquals(
                "https://autodm.example.com/data-deletion?code=" + code,
                deletionResponse.getBody().get("url")
        );
        verify(jdbc).update("DELETE FROM activity_logs WHERE instagram_account_id = ?", 42L);
        verify(jdbc).update("DELETE FROM message_deliveries WHERE instagram_account_id = ?", 42L);
        verify(jdbc).update("DELETE FROM instagram_webhook_events WHERE instagram_account_id = ?", 42L);

        when(complianceRepo.findByConfirmationCode(code)).thenReturn(Optional.of(
                MetaComplianceRequest.builder()
                        .requestType(MetaComplianceService.TYPE_DATA_DELETION)
                        .metaUserId("meta-99")
                        .confirmationCode(code)
                        .status(MetaComplianceService.STATUS_COMPLETED)
                        .accountsAffected(1)
                        .requestedAt(Instant.parse("2026-12-10T00:00:00Z"))
                        .completedAt(Instant.parse("2026-12-10T00:00:01Z"))
                        .build()
        ));

        var statusResponse = controller.dataDeletionStatus(code);
        assertEquals(HttpStatus.OK, statusResponse.getStatusCode());
        assertNotNull(statusResponse.getBody());
        assertEquals("COMPLETED", statusResponse.getBody().get("status"));
        assertEquals(code, statusResponse.getBody().get("confirmationCode"));
    }
}
