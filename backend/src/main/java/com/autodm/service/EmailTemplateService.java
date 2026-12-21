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
    public static final String TEMPLATE_EMAIL_CHANGE_VERIFICATION = "email-change-verification";
    public static final String TEMPLATE_EMAIL_CHANGED_NOTICE = "email-changed-notice";
    public static final String TEMPLATE_PASSWORD_CHANGED_NOTICE = "password-changed-notice";
    public static final String TEMPLATE_ACCOUNT_DELETED_NOTICE = "account-deleted-notice";
    public static final String TEMPLATE_CONTACT_INQUIRY = "contact-inquiry";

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

    public EmailMessage renderEmailChangeVerification(
            String newEmail,
            String rawToken,
            long ttlMinutes,
            String frontendOrigin
    ) {
        String verifyUrl = buildAppLink("/verify-email?mode=email-change&token=" + urlEncode(rawToken), frontendOrigin);
        String expiryLabel = formatDuration(ttlMinutes);
        String subject = "Confirm your new Influexa email address";
        String textBody = """
                Hi,

                We received a request to change your Influexa account email address to %s.

                Confirm your new email address:
                %s

                This link expires in %s. If you did not request this change, you can ignore this email and your current email will remain unchanged.

                — Influexa
                """.formatted(newEmail, verifyUrl, expiryLabel);

        String escapedEmail = HtmlUtils.htmlEscape(newEmail);
        String escapedExpiry = HtmlUtils.htmlEscape(expiryLabel);
        String escapedUrl = HtmlUtils.htmlEscape(verifyUrl);

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f4f4f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:12px;padding:28px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.06em;text-transform:uppercase;color:#047857;">Email Change Verification</p>
                    <h1 style="margin:0 0 16px;font-size:20px;line-height:1.3;color:#09090b;">Confirm your new email address</h1>
                    <p style="margin:0 0 16px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      Click below to confirm changing your Influexa login email to <strong>%s</strong>. This link expires in %s.
                    </p>
                    <a href="%s" style="display:inline-block;background:#09090b;color:#ffffff;text-decoration:none;font-size:14px;font-weight:600;padding:11px 20px;border-radius:8px;">
                      Confirm New Email
                    </a>
                    <p style="margin:20px 0 0;font-size:12px;color:#71717a;">
                      If the button does not work, copy and paste this link into your browser:<br />%s
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(escapedEmail, escapedExpiry, escapedUrl, escapedUrl);

        return new EmailMessage(
                newEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_EMAIL_CHANGE_VERIFICATION
        );
    }

    public EmailMessage renderEmailChangedNotice(String oldEmail, String newEmail) {
        String subject = "Security alert: Your Influexa email address was changed";
        String textBody = """
                Hi,

                The email address on your Influexa account was changed from %s to %s.
                All active sessions have been signed out.

                If you did not authorize this change, contact support immediately.

                — Influexa
                """.formatted(oldEmail, newEmail);

        String escapedOld = HtmlUtils.htmlEscape(oldEmail);
        String escapedNew = HtmlUtils.htmlEscape(newEmail);

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f4f4f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:12px;padding:28px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.06em;text-transform:uppercase;color:#b45309;">Security Notice</p>
                    <h1 style="margin:0 0 16px;font-size:20px;line-height:1.3;color:#09090b;">Your email address was updated</h1>
                    <p style="margin:0 0 12px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      Your Influexa account email was changed from <strong>%s</strong> to <strong>%s</strong>, and all active sessions were signed out.
                    </p>
                    <p style="margin:0;font-size:12px;color:#71717a;">
                      If you did not make this change, contact support immediately.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(escapedOld, escapedNew);

        return new EmailMessage(
                oldEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_EMAIL_CHANGED_NOTICE
        );
    }

    public EmailMessage renderPasswordChangedNotice(String recipientEmail) {
        String subject = "Security alert: Your Influexa password was changed";
        String textBody = """
                Hi,

                Your Influexa account password was just changed. For your security, all active sessions across your devices have been signed out.

                If you did not make this change, reset your password immediately.

                — Influexa
                """;

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f4f4f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:12px;padding:28px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.06em;text-transform:uppercase;color:#b45309;">Security Notice</p>
                    <h1 style="margin:0 0 16px;font-size:20px;line-height:1.3;color:#09090b;">Your password was changed</h1>
                    <p style="margin:0 0 12px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      Your Influexa password was updated and all active sessions were signed out.
                    </p>
                    <p style="margin:0;font-size:12px;color:#71717a;">
                      If you did not perform this action, reset your password immediately.
                    </p>
                  </div>
                </body>
                </html>
                """;

        return new EmailMessage(
                recipientEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_PASSWORD_CHANGED_NOTICE
        );
    }

    public EmailMessage renderAccountDeletedNotice(String recipientEmail) {
        String subject = "Your Influexa account has been deleted";
        String textBody = """
                Hi,

                Your Influexa account has been permanently deleted as requested. All connected Instagram accounts, automation rules, and active sessions have been removed, and any active subscription access has been terminated.

                Billing and payment records required for legal and accounting compliance are retained separately in accordance with our Privacy Policy.

                — Influexa
                """;

        String htmlBody = """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background:#f4f4f5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#18181b;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e4e4e7;border-radius:12px;padding:28px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:600;letter-spacing:0.06em;text-transform:uppercase;color:#991b1b;">Account Deleted</p>
                    <h1 style="margin:0 0 16px;font-size:20px;line-height:1.3;color:#09090b;">Your Influexa account has been deleted</h1>
                    <p style="margin:0 0 12px;font-size:14px;line-height:1.6;color:#3f3f46;">
                      Your account, connected Instagram tokens, automation rules, and active sessions have been permanently removed, and subscription access has been terminated.
                    </p>
                    <p style="margin:0;font-size:12px;color:#71717a;">
                      Required payment and compliance records are retained separately under our Privacy Policy.
                    </p>
                  </div>
                </body>
                </html>
                """;

        return new EmailMessage(
                recipientEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_ACCOUNT_DELETED_NOTICE
        );
    }

    public EmailMessage renderContactInquiry(
            String recipientEmail,
            String fullName,
            String senderEmail,
            String inquirySubject,
            String messageBody,
            String clientIp
    ) {
        String safeName = fullName == null || fullName.isBlank() ? "Website Visitor" : fullName.strip();
        String safeSender = senderEmail == null ? "" : senderEmail.strip();
        String safeSubject = inquirySubject == null || inquirySubject.isBlank() ? "General Inquiry" : inquirySubject.strip();
        String safeMessage = messageBody == null ? "" : messageBody.strip();
        String safeIp = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.strip();

        String subject = "[Influexa Contact] " + safeSubject + " — " + safeName;

        String textBody = """
                New contact inquiry from Influexa

                Name: %s
                Email: %s
                Subject: %s
                Source IP: %s

                Message:
                %s
                """.formatted(safeName, safeSender, safeSubject, safeIp, safeMessage);

        String escapedName = HtmlUtils.htmlEscape(safeName);
        String escapedSender = HtmlUtils.htmlEscape(safeSender);
        String escapedSubject = HtmlUtils.htmlEscape(safeSubject);
        String escapedIp = HtmlUtils.htmlEscape(safeIp);
        String escapedMessage = HtmlUtils.htmlEscape(safeMessage).replace("\n", "<br/>");

        String htmlBody = """
                <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; max-width: 600px; margin: 0 auto; padding: 24px; color: #18181b; background-color: #faf9f6; border: 1px solid #e4e4e7; border-radius: 12px;">
                  <p style="font-size: 12px; text-transform: uppercase; letter-spacing: 0.12em; color: #047857; font-weight: 600; margin: 0 0 8px;">Influexa Contact Form</p>
                  <h2 style="font-size: 20px; margin: 0 0 16px; color: #09090b;">%s</h2>
                  <table style="width: 100%%; border-collapse: collapse; margin-bottom: 16px; font-size: 14px;">
                    <tr><td style="padding: 6px 0; color: #52525b; width: 100px;"><strong>From:</strong></td><td style="padding: 6px 0;">%s &lt;%s&gt;</td></tr>
                    <tr><td style="padding: 6px 0; color: #52525b;"><strong>Source IP:</strong></td><td style="padding: 6px 0;">%s</td></tr>
                  </table>
                  <div style="background: #ffffff; border: 1px solid #e4e4e7; border-radius: 8px; padding: 16px; font-size: 14px; line-height: 1.6; color: #27272a;">
                    %s
                  </div>
                </div>
                """.formatted(escapedSubject, escapedName, escapedSender, escapedIp, escapedMessage);

        return new EmailMessage(
                recipientEmail,
                subject,
                htmlBody,
                textBody,
                TEMPLATE_CONTACT_INQUIRY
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
