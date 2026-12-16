package com.tourneykit.modules.registration.validator;

import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.entity.RegistrationStatus;
import java.util.Collection;

/**
 * Deterministic truth-table calculator for deriving parent Registration.status
 * from its child RegistrationEntry statuses.
 */
public final class RegistrationStatusCalculator {

    private RegistrationStatusCalculator() {}

    public static RegistrationStatus calculate(Collection<RegistrationEntryStatus> entryStatuses) {
        if (entryStatuses == null || entryStatuses.isEmpty()) {
            return RegistrationStatus.PENDING;
        }
        boolean allPending = entryStatuses.stream().allMatch(s -> s == RegistrationEntryStatus.PENDING);
        if (allPending) return RegistrationStatus.PENDING;

        boolean allApproved = entryStatuses.stream().allMatch(s -> s == RegistrationEntryStatus.APPROVED);
        if (allApproved) return RegistrationStatus.APPROVED;

        boolean allRejected = entryStatuses.stream().allMatch(s -> s == RegistrationEntryStatus.REJECTED);
        if (allRejected) return RegistrationStatus.REJECTED;

        boolean allWithdrawn = entryStatuses.stream().allMatch(s -> s == RegistrationEntryStatus.WITHDRAWN);
        if (allWithdrawn) return RegistrationStatus.WITHDRAWN;

        boolean anyApproved = entryStatuses.stream().anyMatch(s -> s == RegistrationEntryStatus.APPROVED);
        if (anyApproved) return RegistrationStatus.PARTIAL_APPROVED;

        return RegistrationStatus.PARTIAL_REVIEWED;
    }
}
