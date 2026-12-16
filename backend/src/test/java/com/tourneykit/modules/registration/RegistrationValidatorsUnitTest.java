package com.tourneykit.modules.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.modules.registration.entity.AthleteIdentityType;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.entity.RegistrationStatus;
import com.tourneykit.modules.registration.validator.AthleteIdentityResolver;
import com.tourneykit.modules.registration.validator.AthleteIdentityResolver.ResolvedIdentity;
import com.tourneykit.modules.registration.validator.RegistrationStatusCalculator;
import java.util.List;
import org.junit.jupiter.api.Test;

class RegistrationValidatorsUnitTest {

    private final AthleteIdentityResolver identityResolver = new AthleteIdentityResolver();

    @Test
    void identityResolver_followsStrictPriorityAndRules() {
        // 1. Email takes highest priority even when phone & userId are present
        ResolvedIdentity r1 = identityResolver.resolve("  Hung@Test.VN ", "+84 901 234 567", 10L, true, false);
        assertThat(r1.identityType()).isEqualTo(AthleteIdentityType.EMAIL);
        assertThat(r1.normalizedIdentity()).isEqualTo("email:hung@test.vn");
        assertThat(r1.normalizedPhone()).isEqualTo("0901234567");

        // 2. Phone fallback normalizes +84 -> 0
        ResolvedIdentity r2 = identityResolver.resolve(null, "+84-909-888-777", 10L, true, false);
        assertThat(r2.identityType()).isEqualTo(AthleteIdentityType.PHONE);
        assertThat(r2.normalizedIdentity()).isEqualTo("phone:0909888777");

        // 3. UserId fallback when contact not strictly required
        ResolvedIdentity r3 = identityResolver.resolve(null, null, 42L, false, true);
        assertThat(r3.identityType()).isEqualTo(AthleteIdentityType.USER);
        assertThat(r3.normalizedIdentity()).isEqualTo("user:42");

        // 4. Anonymous UUID allowed ONLY for TEAM members when allowAnonymous=true
        ResolvedIdentity r4 = identityResolver.resolve(null, null, null, false, true);
        assertThat(r4.identityType()).isEqualTo(AthleteIdentityType.ANONYMOUS);
        assertThat(r4.normalizedIdentity()).startsWith("anon:");

        // 5. Individual/Pair/Multi-Event requires email or phone
        assertThatThrownBy(() -> identityResolver.resolve(null, null, 10L, true, false))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Email hoặc Số điện thoại");
    }

    @Test
    void statusCalculator_coversAllSixDeterministicStates() {
        assertThat(RegistrationStatusCalculator.calculate(List.of(
                RegistrationEntryStatus.PENDING, RegistrationEntryStatus.PENDING)))
                .isEqualTo(RegistrationStatus.PENDING);

        assertThat(RegistrationStatusCalculator.calculate(List.of(
                RegistrationEntryStatus.APPROVED, RegistrationEntryStatus.APPROVED)))
                .isEqualTo(RegistrationStatus.APPROVED);

        assertThat(RegistrationStatusCalculator.calculate(List.of(
                RegistrationEntryStatus.REJECTED, RegistrationEntryStatus.REJECTED)))
                .isEqualTo(RegistrationStatus.REJECTED);

        assertThat(RegistrationStatusCalculator.calculate(List.of(
                RegistrationEntryStatus.WITHDRAWN)))
                .isEqualTo(RegistrationStatus.WITHDRAWN);

        assertThat(RegistrationStatusCalculator.calculate(List.of(
                RegistrationEntryStatus.APPROVED, RegistrationEntryStatus.REJECTED)))
                .isEqualTo(RegistrationStatus.PARTIAL_APPROVED);

        assertThat(RegistrationStatusCalculator.calculate(List.of(
                RegistrationEntryStatus.APPROVED, RegistrationEntryStatus.PENDING)))
                .isEqualTo(RegistrationStatus.PARTIAL_APPROVED);

        assertThat(RegistrationStatusCalculator.calculate(List.of(
                RegistrationEntryStatus.PENDING, RegistrationEntryStatus.REJECTED)))
                .isEqualTo(RegistrationStatus.PARTIAL_REVIEWED);
    }
}
