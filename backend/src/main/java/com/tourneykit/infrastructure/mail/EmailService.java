package com.tourneykit.infrastructure.mail;

import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailUsername;
    private final String fromAddress;

    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${app.mail.from:}") String fromAddress) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailUsername = mailUsername;
        this.fromAddress = fromAddress;
    }

    /**
     * Sends a branded UTF-8 HTML OTP email via Gmail SMTP (JavaMailSender).
     * Falls back to logging the OTP when SMTP credentials are absent (e.g. unit tests).
     */
    public boolean sendRegistrationOtp(String toEmail, String fullName, String otpCode, int expireMinutes) {
        return sendOtpEmail(
                toEmail,
                fullName,
                otpCode,
                expireMinutes,
                "[TourneyKit] Mã OTP xác thực đăng ký: " + otpCode,
                "Xác thực đăng ký tài khoản",
                "Nhập mã OTP 6 chữ số bên dưới để hoàn tất đăng ký tài khoản trên TourneyKit:",
                "Nếu bạn không yêu cầu đăng ký, vui lòng bỏ qua email này."
        );
    }

    public boolean sendPasswordResetOtp(String toEmail, String fullName, String otpCode, int expireMinutes) {
        return sendOtpEmail(
                toEmail,
                fullName,
                otpCode,
                expireMinutes,
                "[TourneyKit] Mã OTP đặt lại mật khẩu: " + otpCode,
                "Yêu cầu đặt lại mật khẩu",
                "Nhập mã OTP 6 chữ số bên dưới để đặt lại mật khẩu mới cho tài khoản TourneyKit của bạn:",
                "Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này — mật khẩu hiện tại vẫn an toàn."
        );
    }

    private boolean sendOtpEmail(
            String toEmail,
            String fullName,
            String otpCode,
            int expireMinutes,
            String subject,
            String heading,
            String introText,
            String footerText) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null || mailUsername == null || mailUsername.isBlank()) {
            log.info("[DEV MAIL FALLBACK] {} -> {} ({}) = {} (valid {} min)",
                    heading, toEmail, fullName, otpCode, expireMinutes);
            return false;
        }
        try {
            MimeMessage mimeMessage = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, "UTF-8");

            String effectiveFrom = (fromAddress != null && !fromAddress.isBlank()) ? fromAddress : mailUsername;
            helper.setFrom(effectiveFrom, "TourneyKit");
            helper.setTo(toEmail);
            helper.setSubject(subject);

            String htmlBody = """
                    <div style="font-family:Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;background:#0b1b22;color:#f1f5f9;border-radius:12px;">
                      <div style="font-size:12px;letter-spacing:2px;color:#22d3ee;font-weight:700;text-transform:uppercase;">TourneyKit</div>
                      <h2 style="margin:8px 0 12px 0;color:#ffffff;">%s</h2>
                      <p style="font-size:14px;color:#cbd5e1;line-height:1.6;">
                        Xin chào <strong style="color:#ffffff;">%s</strong>,<br/>
                        %s
                      </p>
                      <div style="margin:20px 0;padding:16px;text-align:center;background:#041015;border:1px solid #164e63;border-radius:10px;font-size:32px;font-weight:800;letter-spacing:10px;color:#22d3ee;">
                        %s
                      </div>
                      <p style="font-size:12px;color:#94a3b8;line-height:1.5;">
                        Mã có hiệu lực trong <strong>%d phút</strong>. %s
                      </p>
                    </div>
                    """.formatted(
                    escapeHtml(heading),
                    escapeHtml(fullName),
                    escapeHtml(introText),
                    otpCode,
                    expireMinutes,
                    escapeHtml(footerText));

            helper.setText(htmlBody, true);
            sender.send(mimeMessage);
            log.info("Sent Gmail SMTP HTML OTP email ({}) to {}", heading, toEmail);
            return true;
        } catch (Exception ex) {
            log.warn("Gmail SMTP send failed for {} ({}). Fallback OTP log: {}", toEmail, ex.getMessage(), otpCode);
            return false;
        }
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
