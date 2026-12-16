package com.autodm.service;

import com.autodm.dto.EmailMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class EmailTemplateService {

    public static final String TEMPLATE_TOKEN_EXPIRY_WARNING = "token-expiry-warning";
    public static final String TEMPLATE_MONTHLY_USAGE_ALERT = "monthly-dm-usage-alert";
    public static final String TEMPLATE_EMAIL_VERIFICATION = "email-verification";
    public static final String TEMPLATE_PASSWORD_RESET = "password-reset";

    private static final DateTimeFormatter EXPIRY_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'IST'", Locale.ENGLISH)
                    .withZone(ZoneId.of("Asia/Kolkata"));

    private final String frontendUrl;

    public EmailTemplateService(@Value("${app.frontend-url:}") String frontendUrl) {
        this.frontendUrl = normalizeBaseUrl(frontendUrl);
    }

    public EmailMessage renderTokenExpiryWarning(
            String recipientEmail,
            String instagramUsername,
            long daysLeft,
            Instant expiresAt,
            String failureReason
    ) {
        String safeUsername = (instagramUsername == null || instagramUsername.isBlank())
                ? "your Instagram account"
                : "@" + instagramUsername.strip().replaceAll("^@+", "");
        long displayDays = Math.max(0L, daysLeft);
        String expiryFormatted = expiresAt != null ? EXPIRY_DATE_FORMAT.format(expiresAt) : "soon";
        String reconnectUrl = buildAppLink("/instagram");
        String reasonLine = (failureReason == null || failureReason.isBlank())
                ? "Automatic token refresh could not complete."
                : "Automatic token refresh failed (" + failureReason.strip() + ").";

        String subject = "Action required: Reconnect " + safeUsername + " on AutoDM ("
                + displayDays + (displayDays == 1 ? " day" : " days") + " left)";

        String textBody = """
                Hi,

                Your Instagram connection for %s on AutoDM is expiring in %d %s (on %s).
                %s

                If the token expires, automated comment-to-DM replies for %s will stop until you reconnect.

                Reconnect your Instagram account here:
                %s

                — AutoDM
                """.formatted(
                safeUsername,
                displayDays,
                displayDays == 1 ? "day" : "days",
                expiryFormatted,
                reasonLine,
                safeUsername,
                reconnectUrl
        );

        String escapedUsername = HtmlUtils.htmlEscape(safeUsername);
        String escapedExpiry = HtmlUtils.htmlEscape(expiryFormatted);
        String escapedReason = HtmlUtils.htmlEscape(reasonLine);
        String escapedUrl = HtmlUtils.htmlEscape(reconnectUrl);

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f4f4f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:12px;padding:28px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.06em;text-transform:uppercase;color:#b45309;">Token Expiry Warning</p>
                    <h1 style="margin:0 0 16px;font-size:20px;line-height:1.3;color:#09090b;">Reconnect %s before access expires</h1>
                    <p style="margin:0 0 12px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      Your Instagram access token for <strong>%s</strong> has <strong>%d %s</strong> remaining and expires on <strong>%s</strong>.
                    </p>
                    <p style="margin:0 0 20px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      %s Automated DM replies will pause if the token expires.
                    </p>
                    <a href="%s" style="display:inline-block;background:#09090b;color:#ffffff;text-decoration:none;font-size:14px;font-weight:600;padding:10px 18px;border-radius:8px;">
                      Reconnect Instagram Account
                    </a>
                    <p style="margin:24px 0 0;font-size:12px;color:#71717a;">
                      If the button does not work, open: %s
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(
                escapedUsername,
                escapedUsername,
                displayDays,
                displayDays == 1 ? "day" : "days",
                escapedExpiry,
                escapedReason,
                escapedUrl,
                escapedUrl
        );

        return new EmailMessage(
                recipientEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_TOKEN_EXPIRY_WARNING
        );
    }

    public EmailMessage renderMonthlyUsageAlert(
            String recipientEmail,
            int thresholdPercent,
            long sentCount,
            long monthlyLimit,
            String usageMonth
    ) {
        String monthLabel = (usageMonth == null || usageMonth.isBlank()) ? "this month" : usageMonth.strip();
        String dashboardUrl = buildAppLink("/dashboard");
        long remaining = Math.max(0L, monthlyLimit - sentCount);
        boolean limitReached = thresholdPercent >= 100;

        String subject = limitReached
                ? "AutoDM monthly limit reached: " + sentCount + "/" + monthlyLimit + " DMs sent (" + monthLabel + ")"
                : "AutoDM usage alert: " + thresholdPercent + "% of monthly DM limit used (" + sentCount + "/" + monthlyLimit + ")";

        String headline = limitReached
                ? "You have reached 100% of your monthly DM limit"
                : "You have used " + thresholdPercent + "% of your monthly DM limit";

        String textBody = """
                Hi,

                %s for %s.

                DMs sent this month: %d
                Monthly DM limit: %d
                Remaining in monthly allowance: %d

                Review your usage and automation activity:
                %s

                — AutoDM
                """.formatted(headline, monthLabel, sentCount, monthlyLimit, remaining, dashboardUrl);

        String escapedMonth = HtmlUtils.htmlEscape(monthLabel);
        String escapedHeadline = HtmlUtils.htmlEscape(headline);
        String escapedUrl = HtmlUtils.htmlEscape(dashboardUrl);
        String badgeColor = limitReached ? "#be123c" : "#b45309";
        String badgeText = limitReached ? "100% Limit Reached" : thresholdPercent + "% Usage Notice";

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f4f4f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:12px;padding:28px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.06em;text-transform:uppercase;color:%s;">%s</p>
                    <h1 style="margin:0 0 16px;font-size:20px;line-height:1.3;color:#09090b;">%s</h1>
                    <p style="margin:0 0 16px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      Here is your AutoDM usage summary for <strong>%s</strong>:
                    </p>
                    <table style="width:100%%;border-collapse:collapse;margin:0 0 20px;font-size:14px;">
                      <tr>
                        <td style="padding:8px 0;border-bottom:1px solid #f4f4f5;color:#71717a;">DMs sent</td>
                        <td style="padding:8px 0;border-bottom:1px solid #f4f4f5;text-align:right;font-weight:600;">%d</td>
                      </tr>
                      <tr>
                        <td style="padding:8px 0;border-bottom:1px solid #f4f4f5;color:#71717a;">Monthly limit</td>
                        <td style="padding:8px 0;border-bottom:1px solid #f4f4f5;text-align:right;font-weight:600;">%d</td>
                      </tr>
                      <tr>
                        <td style="padding:8px 0;color:#71717a;">Remaining allowance</td>
                        <td style="padding:8px 0;text-align:right;font-weight:600;">%d</td>
                      </tr>
                    </table>
                    <a href="%s" style="display:inline-block;background:#09090b;color:#ffffff;text-decoration:none;font-size:14px;font-weight:600;padding:10px 18px;border-radius:8px;">
                      Open Dashboard
                    </a>
                    <p style="margin:24px 0 0;font-size:12px;color:#71717a;">
                      If the button does not work, open: %s
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(
                badgeColor,
                badgeText,
                escapedHeadline,
                escapedMonth,
                sentCount,
                monthlyLimit,
                remaining,
                escapedUrl,
                escapedUrl
        );

        return new EmailMessage(
                recipientEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_MONTHLY_USAGE_ALERT
        );
    }

    public EmailMessage renderEmailVerification(
            String recipientEmail,
            String token,
            long expiresInMinutes,
            String originOverride
    ) {
        String verificationUrl = buildAppLink("/verify-email?token=" + urlEncode(token), originOverride);
        String expiryLabel = formatDuration(expiresInMinutes);
        String subject = "Verify your email for Influexa";

        String textBody = """
                Hi,

                Welcome to Influexa! Please verify your email address to activate your workspace.

                Verify your email here (link expires in %s):
                %s

                If you did not create an Influexa account, you can safely ignore this email.

                — Influexa
                """.formatted(expiryLabel, verificationUrl);

        String escapedExpiry = HtmlUtils.htmlEscape(expiryLabel);
        String escapedUrl = HtmlUtils.htmlEscape(verificationUrl);

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f7f4ee;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:16px;padding:32px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.08em;text-transform:uppercase;color:#065f46;">Email Verification</p>
                    <h1 style="margin:0 0 16px;font-size:22px;line-height:1.3;color:#09090b;">Confirm your email address</h1>
                    <p style="margin:0 0 14px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      Thanks for signing up for Influexa. Click the button below to verify your email address and sign in to your workspace.
                    </p>
                    <p style="margin:0 0 22px;font-size:13px;line-height:1.5;color:#52525b;">
                      This verification link will expire in <strong>%s</strong>.
                    </p>
                    <a href="%s" style="display:inline-block;background:#18181b;color:#f7f4ee;text-decoration:none;font-size:14px;font-weight:600;padding:12px 22px;border-radius:9999px;">
                      Verify Email Address
                    </a>
                    <p style="margin:24px 0 0;font-size:12px;line-height:1.6;color:#71717a;word-break:break-all;">
                      If the button does not work, copy and paste this link into your browser:<br />%s
                    </p>
                    <p style="margin:16px 0 0;font-size:12px;color:#a1a1aa;">
                      If you did not create an account, you can safely ignore this email.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(escapedExpiry, escapedUrl, escapedUrl);

        return new EmailMessage(
                recipientEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_EMAIL_VERIFICATION
        );
    }

    public EmailMessage renderPasswordReset(
            String recipientEmail,
            String token,
            long expiresInMinutes,
            String originOverride
    ) {
        String resetUrl = buildAppLink("/reset-password?token=" + urlEncode(token), originOverride);
        String expiryLabel = formatDuration(expiresInMinutes);
        String subject = "Reset your Influexa password";

        String textBody = """
                Hi,

                We received a request to reset the password for your Influexa account.

                Reset your password here (link expires in %s):
                %s

                If you did not request a password reset, you can safely ignore this email — your password will remain unchanged.

                — Influexa
                """.formatted(expiryLabel, resetUrl);

        String escapedExpiry = HtmlUtils.htmlEscape(expiryLabel);
        String escapedUrl = HtmlUtils.htmlEscape(resetUrl);

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f7f4ee;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:16px;padding:32px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.08em;text-transform:uppercase;color:#065f46;">Password Reset</p>
                    <h1 style="margin:0 0 16px;font-size:22px;line-height:1.3;color:#09090b;">Reset your password</h1>
                    <p style="margin:0 0 14px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      We received a request to reset the password for your Influexa account. Click the button below to choose a new password.
                    </p>
                    <p style="margin:0 0 22px;font-size:13px;line-height:1.5;color:#52525b;">
                      For your security, this link expires in <strong>%s</strong> and can only be used once.
                    </p>
                    <a href="%s" style="display:inline-block;background:#18181b;color:#f7f4ee;text-decoration:none;font-size:14px;font-weight:600;padding:12px 22px;border-radius:9999px;">
                      Reset Password
                    </a>
                    <p style="margin:24px 0 0;font-size:12px;line-height:1.6;color:#71717a;word-break:break-all;">
                      If the button does not work, copy and paste this link into your browser:<br />%s
                    </p>
                    <p style="margin:16px 0 0;font-size:12px;color:#a1a1aa;">
                      If you did not request this, you can safely ignore this email.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(escapedExpiry, escapedUrl, escapedUrl);

        return new EmailMessage(
                recipientEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_PASSWORD_RESET
        );
    }

    private String buildAppLink(String path) {
        return buildAppLink(path, null);
    }

    private String buildAppLink(String path, String originOverride) {
        if (!frontendUrl.isBlank()) {
            return frontendUrl + path;
        }
        String normalizedOverride = normalizeBaseUrl(originOverride);
        if (!normalizedOverride.isBlank()) {
            return normalizedOverride + path;
        }
        return path;
    }

    private static String formatDuration(long minutes) {
        long safeMinutes = Math.max(1L, minutes);
        if (safeMinutes >= 60 && safeMinutes % 60 == 0) {
            long hours = safeMinutes / 60;
            return hours == 1 ? "1 hour" : hours + " hours";
        }
        return safeMinutes == 1 ? "1 minute" : safeMinutes + " minutes";
    }

    private static String urlEncode(String value) {
        return java.net.URLEncoder.encode(value == null ? "" : value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.strip();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return "";
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
