package com.tourneykit.modules.registration.validator;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.registration.entity.AthleteIdentityType;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Resolves canonical athlete identity within a tournament strictly in priority order:
 * 1. EMAIL  -> "email:<lower(trim(email))>"
 * 2. PHONE  -> "phone:<normalized_digits>"
 * 3. USER   -> "user:<userId>"
 * 4. ANONYMOUS -> "anon:<uuid>" (ONLY allowed for TEAM members when contact is not required)
 */
@Component
public class AthleteIdentityResolver {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public record ResolvedIdentity(
            AthleteIdentityType identityType,
            String normalizedIdentity,
            String normalizedEmail,
            String normalizedPhone
    ) {}

    public ResolvedIdentity resolve(
            String rawEmail,
            String rawPhone,
            Long userId,
            boolean requireEmailOrPhone,
            boolean allowAnonymous) {

        String email = normalizeEmail(rawEmail);
        String phone = normalizePhone(rawPhone);

        if (requireEmailOrPhone && email == null && phone == null) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Vận động viên tham gia cá nhân, đôi hoặc nhiều nội dung bắt buộc phải có Email hoặc Số điện thoại");
        }

        if (email != null) {
            return new ResolvedIdentity(AthleteIdentityType.EMAIL, "email:" + email, email, phone);
        }
        if (phone != null) {
            return new ResolvedIdentity(AthleteIdentityType.PHONE, "phone:" + phone, null, phone);
        }
        if (userId != null) {
            return new ResolvedIdentity(AthleteIdentityType.USER, "user:" + userId, null, null);
        }
        if (allowAnonymous) {
            return new ResolvedIdentity(AthleteIdentityType.ANONYMOUS, "anon:" + UUID.randomUUID(), null, null);
        }
        throw new AppException(ErrorCode.BAD_REQUEST,
                "Không thể định danh vận động viên: vui lòng cung cấp Email hoặc Số điện thoại");
    }

    public String normalizeEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            return null;
        }
        String trimmed = rawEmail.trim().toLowerCase();
        if (!EMAIL_PATTERN.matcher(trimmed).matches()) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Email vận động viên không đúng định dạng: " + rawEmail);
        }
        return trimmed;
    }

    public String normalizePhone(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            return null;
        }
        String digits = rawPhone.replaceAll("[^0-9]", "");
        if (digits.startsWith("84") && digits.length() >= 10) {
            digits = "0" + digits.substring(2);
        }
        if (digits.length() < 8 || digits.length() > 15) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Số điện thoại vận động viên không hợp lệ: " + rawPhone);
        }
        return digits;
    }
}
