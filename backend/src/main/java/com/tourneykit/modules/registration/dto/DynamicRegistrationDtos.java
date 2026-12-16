package com.tourneykit.modules.registration.dto;

import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentFieldResponse;
import com.tourneykit.modules.registration.entity.AthleteIdentityType;
import com.tourneykit.modules.registration.entity.ParticipantRole;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.entity.RegistrationStatus;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class DynamicRegistrationDtos {

    private DynamicRegistrationDtos() {}

    public record PublicEventOption(
            Long id,
            String eventCode,
            String name,
            ParticipationType participationType,
            GenderRule genderRule,
            int minParticipants,
            int maxParticipants,
            Integer maxEntries,
            long activeEntriesCount,
            Integer remainingSlots
    ) {}

    public record PublicRegistrationSchemaResponse(
            Long tournamentId,
            String code,
            String inviteCode,
            String title,
            String status,
            boolean registrationOpen,
            Long sportId,
            String sportCode,
            String sportName,
            boolean usesJerseyNumber,
            Integer jerseyMin,
            Integer jerseyMax,
            boolean allowMultiEventRegistration,
            int maxEventsPerAthlete,
            List<PublicEventOption> events,
            List<TournamentFieldResponse> fields
    ) {}

    public record ContactInput(
            @NotBlank(message = "Tên người liên hệ không được để trống") @Size(max = 150)
            String name,
            @NotBlank(message = "Email liên hệ không được để trống") @Email(message = "Email liên hệ không đúng định dạng") @Size(max = 190)
            String email,
            @Size(max = 30)
            String phone
    ) {}

    public record AthleteInput(
            @NotBlank(message = "Họ tên vận động viên không được để trống") @Size(max = 150)
            String fullName,
            @Size(max = 190)
            String email,
            @Size(max = 30)
            String phone,
            @Size(max = 16)
            String gender,
            LocalDate dateOfBirth,
            Map<String, Object> profileAttributes
    ) {}

    public record TeamInput(
            @NotBlank(message = "Tên đội không được để trống") @Size(max = 150)
            String name,
            Map<String, Object> attributes
    ) {}

    public record MemberInput(
            @NotBlank(message = "Họ tên thành viên không được để trống") @Size(max = 150)
            String fullName,
            @Size(max = 190)
            String email,
            @Size(max = 30)
            String phone,
            @Size(max = 16)
            String gender,
            LocalDate dateOfBirth,
            ParticipantRole role,
            Integer jerseyNumber,
            Map<String, Object> profileAttributes,
            Map<String, Object> participantAttributes
    ) {}

    public record EntrySubmissionInput(
            @NotNull(message = "eventId không được để trống")
            Long eventId,
            @Valid TeamInput team,
            @Valid AthleteInput partner,
            @Valid List<MemberInput> members,
            Map<String, Object> participantAttributes,
            Map<String, Object> partnerParticipantAttributes,
            Map<String, Object> entryAttributes
    ) {}

    public record SubmitRegistrationRequest(
            @Size(max = 80)
            String idempotencyKey,
            @Valid @NotNull(message = "Thông tin liên hệ không được để trống")
            ContactInput contact,
            @Valid
            AthleteInput primaryAthlete,
            @Valid @NotEmpty(message = "Phải chọn ít nhất một nội dung thi đấu")
            List<EntrySubmissionInput> entries
    ) {}

    public record ReviewEntryRequest(
            @NotNull(message = "Trạng thái đích không được để trống")
            RegistrationEntryStatus targetStatus,
            @Size(max = 500)
            String reviewNote
    ) {}

    public record ParticipantResponse(
            Long id,
            Long athleteId,
            String fullName,
            AthleteIdentityType identityType,
            String gender,
            LocalDate dateOfBirth,
            ParticipantRole role,
            Integer jerseyNumber,
            Map<String, Object> participantAttributes,
            Map<String, Object> athleteSnapshot,
            Instant snapshotLockedAt,
            boolean active
    ) {}

    public record RegistrationEntryDetailResponse(
            Long id,
            Long registrationId,
            Long tournamentId,
            Long eventId,
            String eventCode,
            String eventName,
            ParticipationType participationType,
            Long teamId,
            String entryName,
            RegistrationEntryStatus status,
            Map<String, Object> entryAttributes,
            String reviewNote,
            Long reviewedBy,
            Instant reviewedAt,
            Instant createdAt,
            List<ParticipantResponse> participants
    ) {}

    public record RegistrationDetailResponse(
            Long id,
            Long tournamentId,
            Long submittedByUserId,
            String contactName,
            String contactEmail,
            String contactPhone,
            RegistrationStatus status,
            String idempotencyKey,
            Instant createdAt,
            Instant updatedAt,
            List<RegistrationEntryDetailResponse> entries
    ) {}
}
