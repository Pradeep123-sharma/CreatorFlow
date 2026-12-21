package com.autodm.service;

import com.autodm.dto.EmailMessage;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
public class TransactionalEmailService {

    private final boolean enabled;
    private final String provider;
    private final String fromAddress;
    private final String resendApiKey;
    private final String resendBaseUrl;
    private final RestClient restClient;
    private final JavaMailSender mailSender;
    private final Environment environment;

    @Autowired
    public TransactionalEmailService(
            @Value("${app.email.enabled:true}") boolean enabled,
            @Value("${app.email.provider:log}") String provider,
            @Value("${app.email.from:AutoDM <noreply@autodm.example.com>}") String fromAddress,
            @Value("${app.email.resend.api-key:}") String resendApiKey,
            @Value("${app.email.resend.base-url:https://api.resend.com}") String resendBaseUrl,
            @Value("${app.email.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${app.email.read-timeout-ms:10000}") int readTimeoutMs,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ObjectProvider<Environment> environmentProvider
    ) {
        this(
                enabled,
                provider,
                fromAddress,
                resendApiKey,
                resendBaseUrl,
                createRestClient(connectTimeoutMs, readTimeoutMs),
                mailSenderProvider != null ? mailSenderProvider.getIfAvailable() : null,
                environmentProvider != null ? environmentProvider.getIfAvailable() : null
        );
    }

    TransactionalEmailService(
            boolean enabled,
            String provider,
            String fromAddress,
            String resendApiKey,
            String resendBaseUrl,
            RestClient restClient,
            JavaMailSender mailSender
    ) {
        this(enabled, provider, fromAddress, resendApiKey, resendBaseUrl, restClient, mailSender, null);
    }

    TransactionalEmailService(
            boolean enabled,
            String provider,
            String fromAddress,
            String resendApiKey,
            String resendBaseUrl,
            RestClient restClient,
            JavaMailSender mailSender,
            Environment environment
    ) {
        this.enabled = enabled;
        this.provider = provider == null ? "log" : provider.strip().toLowerCase(Locale.ROOT);
        this.fromAddress = fromAddress == null ? "" : fromAddress.strip();
        this.resendApiKey = resendApiKey == null ? "" : resendApiKey.strip();
        this.resendBaseUrl = trimTrailingSlash(resendBaseUrl == null || resendBaseUrl.isBlank()
                ? "https://api.resend.com"
                : resendBaseUrl.strip());
        this.restClient = restClient;
        this.mailSender = mailSender;
        this.environment = environment;
    }

    public boolean isRealDeliveryConfigured() {
        if (!enabled) {
            return false;
        }
        return switch (provider) {
            case "resend" -> !resendApiKey.isBlank() && !fromAddress.isBlank();
            case "smtp" -> mailSender != null && !fromAddress.isBlank();
            default -> false;
        };
    }

    private boolean isProductionProfile() {
        if (environment == null) {
            return false;
        }
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile));
    }

    public boolean send(EmailMessage message) {
        if (message == null || message.to() == null || message.to().isBlank()) {
            return false;
        }
        if (!enabled || "none".equals(provider) || "disabled".equals(provider)) {
            log.debug("Transactional email skipped (disabled) template={} to={}",
                    message.templateName(), message.to());
            return false;
        }

        return switch (provider) {
            case "log", "mock" -> {
                if (isProductionProfile()) {
                    log.error("Non-delivery email provider '{}' is active in production; refusing to report delivery success for template={} to={}",
                            provider, message.templateName(), message.to());
                    yield false;
                }
                log.info("[Email:{}] template={} to={} subject=\"{}\"",
                        provider, message.templateName(), message.to(), message.subject());
                yield true;
            }
            case "resend" -> sendViaResend(message);
            case "smtp" -> sendViaSmtp(message);
            default -> {
                log.warn("Unknown transactional email provider '{}'; email template={} to={} not sent",
                        provider, message.templateName(), message.to());
                yield false;
            }
        };
    }

    private boolean sendViaResend(EmailMessage message) {
        if (resendApiKey.isBlank() || fromAddress.isBlank()) {
            log.warn("Resend email provider configured without api-key or from address; skipping template={}",
                    message.templateName());
            return false;
        }
        try {
            Map<String, Object> payload = Map.of(
                    "from", fromAddress,
                    "to", List.of(message.to()),
                    "subject", message.subject(),
                    "html", message.htmlBody(),
                    "text", message.textBody()
            );

            restClient.post()
                    .uri(resendBaseUrl + "/emails")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + resendApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("[Email:resend] Sent template={} to={}", message.templateName(), message.to());
            return true;
        } catch (RestClientResponseException ex) {
            log.warn("[Email:resend] Failed sending template={} to={} status={}",
                    message.templateName(), message.to(), ex.getStatusCode());
            return false;
        } catch (RestClientException ex) {
            log.warn("[Email:resend] Failed sending template={} to={}: {}",
                    message.templateName(), message.to(), ex.getClass().getSimpleName());
            return false;
        }
    }

    private boolean sendViaSmtp(EmailMessage message) {
        if (mailSender == null || fromAddress.isBlank()) {
            log.warn("SMTP email provider configured but JavaMailSender or from address is unavailable; skipping template={}",
                    message.templateName());
            return false;
        }
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage,
                    true,
                    StandardCharsets.UTF_8.name()
            );
            helper.setFrom(fromAddress);
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.textBody(), message.htmlBody());
            mailSender.send(mimeMessage);
            log.info("[Email:smtp] Sent template={} to={}", message.templateName(), message.to());
            return true;
        } catch (MessagingException | RuntimeException ex) {
            log.warn("[Email:smtp] Failed sending template={} to={}: {}",
                    message.templateName(), message.to(), ex.getClass().getSimpleName());
            return false;
        }
    }

    private static RestClient createRestClient(int connectTimeoutMs, int readTimeoutMs) {
        int safeConnect = Math.max(500, connectTimeoutMs);
        int safeRead = Math.max(500, readTimeoutMs);
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(safeConnect))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(safeRead));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
