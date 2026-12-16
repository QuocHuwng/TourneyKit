package com.tourneykit.modules.auth.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.mail.EmailService;
import com.tourneykit.modules.auth.dto.AuthResponse;
import com.tourneykit.modules.auth.dto.ForgotPasswordRequest;
import com.tourneykit.modules.auth.dto.LoginRequest;
import com.tourneykit.modules.auth.dto.OtpRequestResponse;
import com.tourneykit.modules.auth.dto.RegisterRequest;
import com.tourneykit.modules.auth.dto.ResetPasswordRequest;
import com.tourneykit.modules.auth.dto.VerifyOtpRequest;
import com.tourneykit.modules.auth.entity.EmailOtpVerification;
import com.tourneykit.modules.auth.entity.PasswordResetOtp;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.EmailOtpRepository;
import com.tourneykit.modules.auth.repository.PasswordResetOtpRepository;
import com.tourneykit.modules.auth.repository.UserRepository;
import com.tourneykit.security.jwt.JwtService;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final int OTP_EXPIRE_MINUTES = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_VERIFY_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final EmailOtpRepository emailOtpRepository;
    private final PasswordResetOtpRepository passwordResetOtpRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;
    private final boolean exposeDevOtp;

    public AuthService(
            UserRepository userRepository,
            EmailOtpRepository emailOtpRepository,
            PasswordResetOtpRepository passwordResetOtpRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EmailService emailService,
            @Value("${app.mail.expose-dev-otp:false}") boolean exposeDevOtp) {
        this.userRepository = userRepository;
        this.emailOtpRepository = emailOtpRepository;
        this.passwordResetOtpRepository = passwordResetOtpRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailService = emailService;
        this.exposeDevOtp = exposeDevOtp;
    }

    @Transactional
    public OtpRequestResponse requestRegisterOtp(RegisterRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new AppException(ErrorCode.CONFLICT, "Email đã được đăng ký");
        }

        emailOtpRepository.findTopByEmailIgnoreCaseOrderByCreatedAtDesc(normalizedEmail)
                .ifPresent(latest -> {
                    long elapsed = Duration.between(latest.getCreatedAt(), Instant.now()).getSeconds();
                    if (!latest.isVerified() && elapsed < RESEND_COOLDOWN_SECONDS) {
                        long wait = RESEND_COOLDOWN_SECONDS - elapsed;
                        throw new AppException(ErrorCode.RATE_LIMITED,
                                "Vui lòng đợi " + wait + " giây trước khi yêu cầu gửi lại mã OTP");
                    }
                });

        String otpCode = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        EmailOtpVerification record = EmailOtpVerification.builder()
                .email(normalizedEmail)
                .otpCode(otpCode)
                .fullName(req.fullName().trim())
                .passwordHash(passwordEncoder.encode(req.password()))
                .expiresAt(Instant.now().plus(Duration.ofMinutes(OTP_EXPIRE_MINUTES)))
                .attempts(0)
                .verified(false)
                .build();
        emailOtpRepository.save(record);

        boolean sentViaSmtp = emailService.sendRegistrationOtp(
                normalizedEmail, record.getFullName(), otpCode, OTP_EXPIRE_MINUTES);

        return new OtpRequestResponse(
                normalizedEmail,
                OTP_EXPIRE_MINUTES * 60,
                RESEND_COOLDOWN_SECONDS,
                sentViaSmtp,
                (!sentViaSmtp && exposeDevOtp) ? otpCode : null
        );
    }

    @Transactional
    public AuthResponse verifyRegisterOtp(VerifyOtpRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new AppException(ErrorCode.CONFLICT, "Email đã được đăng ký");
        }

        EmailOtpVerification latest = emailOtpRepository
                .findTopByEmailIgnoreCaseOrderByCreatedAtDesc(normalizedEmail)
                .orElseThrow(() -> new AppException(ErrorCode.BAD_REQUEST,
                        "Chưa có yêu cầu mã OTP cho email này. Vui lòng gửi lại mã."));

        if (latest.isVerified()) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Mã OTP này đã được sử dụng");
        }
        if (Instant.now().isAfter(latest.getExpiresAt())) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Mã OTP đã hết hạn. Vui lòng yêu cầu mã mới.");
        }
        if (latest.getAttempts() >= MAX_VERIFY_ATTEMPTS) {
            throw new AppException(ErrorCode.RATE_LIMITED,
                    "Bạn đã nhập sai OTP quá 5 lần. Vui lòng yêu cầu gửi lại mã mới.");
        }

        if (!latest.getOtpCode().equals(req.otpCode().trim())) {
            latest.setAttempts(latest.getAttempts() + 1);
            emailOtpRepository.save(latest);
            int remaining = MAX_VERIFY_ATTEMPTS - latest.getAttempts();
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Mã OTP không chính xác (còn " + remaining + " lần thử)");
        }

        latest.setVerified(true);
        emailOtpRepository.save(latest);

        User user = User.builder()
                .email(normalizedEmail)
                .fullName(latest.getFullName())
                .passwordHash(latest.getPasswordHash())
                .systemRole("USER")
                .active(true)
                .emailVerified(true)
                .build();
        user = userRepository.save(user);
        return toAuthResponse(user);
    }

    @Transactional
    public OtpRequestResponse requestForgotPasswordOtp(ForgotPasswordRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy tài khoản với email này"));
        if (!user.isActive()) {
            throw new AppException(ErrorCode.FORBIDDEN, "Tài khoản này đang bị khóa bởi Quản trị viên");
        }

        passwordResetOtpRepository.findTopByEmailIgnoreCaseOrderByCreatedAtDesc(normalizedEmail)
                .ifPresent(latest -> {
                    long elapsed = Duration.between(latest.getCreatedAt(), Instant.now()).getSeconds();
                    if (!latest.isUsed() && elapsed < RESEND_COOLDOWN_SECONDS) {
                        long wait = RESEND_COOLDOWN_SECONDS - elapsed;
                        throw new AppException(ErrorCode.RATE_LIMITED,
                                "Vui lòng đợi " + wait + " giây trước khi gửi lại mã OTP");
                    }
                });

        String otpCode = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        passwordResetOtpRepository.save(PasswordResetOtp.builder()
                .email(normalizedEmail)
                .otpCode(otpCode)
                .expiresAt(Instant.now().plus(Duration.ofMinutes(OTP_EXPIRE_MINUTES)))
                .attempts(0)
                .used(false)
                .build());

        boolean sentViaSmtp = emailService.sendPasswordResetOtp(
                normalizedEmail, user.getFullName(), otpCode, OTP_EXPIRE_MINUTES);

        return new OtpRequestResponse(
                normalizedEmail,
                OTP_EXPIRE_MINUTES * 60,
                RESEND_COOLDOWN_SECONDS,
                sentViaSmtp,
                (!sentViaSmtp && exposeDevOtp) ? otpCode : null
        );
    }

    @Transactional
    public void resetPasswordWithOtp(ResetPasswordRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy tài khoản với email này"));

        PasswordResetOtp latest = passwordResetOtpRepository
                .findTopByEmailIgnoreCaseOrderByCreatedAtDesc(normalizedEmail)
                .orElseThrow(() -> new AppException(ErrorCode.BAD_REQUEST,
                        "Chưa có yêu cầu mã OTP đặt lại mật khẩu cho email này"));

        if (latest.isUsed()) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Mã OTP này đã được sử dụng");
        }
        if (Instant.now().isAfter(latest.getExpiresAt())) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Mã OTP đã hết hạn. Vui lòng yêu cầu mã mới.");
        }
        if (latest.getAttempts() >= MAX_VERIFY_ATTEMPTS) {
            throw new AppException(ErrorCode.RATE_LIMITED,
                    "Bạn đã nhập sai OTP quá 5 lần. Vui lòng yêu cầu mã mới.");
        }

        if (!latest.getOtpCode().equals(req.otpCode().trim())) {
            latest.setAttempts(latest.getAttempts() + 1);
            passwordResetOtpRepository.save(latest);
            int remaining = MAX_VERIFY_ATTEMPTS - latest.getAttempts();
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Mã OTP không chính xác (còn " + remaining + " lần thử)");
        }

        latest.setUsed(true);
        passwordResetOtpRepository.save(latest);

        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new AppException(ErrorCode.CONFLICT, "Email đã được đăng ký");
        }
        User user = User.builder()
                .email(normalizedEmail)
                .fullName(req.fullName().trim())
                .passwordHash(passwordEncoder.encode(req.password()))
                .systemRole("USER")
                .active(true)
                .emailVerified(false)
                .build();
        user = userRepository.save(user);
        return toAuthResponse(user);
    }

    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED, "Email hoặc mật khẩu không đúng"));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Email hoặc mật khẩu không đúng");
        }
        if (!user.isActive()) {
            throw new AppException(ErrorCode.FORBIDDEN, "Tài khoản của bạn đã bị khóa bởi Quản trị viên");
        }
        return toAuthResponse(user);
    }

    public AuthResponse.UserSummaryDto me(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        return toSummary(user);
    }

    private AuthResponse toAuthResponse(User user) {
        String token = jwtService.generateToken(user.getEmail(), user.getId(), user.getSystemRole());
        return new AuthResponse(token, toSummary(user));
    }

    private AuthResponse.UserSummaryDto toSummary(User user) {
        return new AuthResponse.UserSummaryDto(
                user.getId(), user.getFullName(), user.getEmail(), user.getSystemRole());
    }
}
