package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.UserRepository;
import com.tourneykit.modules.registration.entity.AthleteIdentityType;
import com.tourneykit.modules.registration.entity.ParticipantRole;
import com.tourneykit.modules.registration.entity.Registration;
import com.tourneykit.modules.registration.entity.RegistrationEntry;
import com.tourneykit.modules.registration.entity.RegistrationEntryParticipant;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.entity.RegistrationStatus;
import com.tourneykit.modules.registration.entity.RegistrationUniqueClaim;
import com.tourneykit.modules.registration.entity.TournamentAthlete;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.registration.repository.RegistrationEntryParticipantRepository;
import com.tourneykit.modules.registration.repository.RegistrationEntryRepository;
import com.tourneykit.modules.registration.repository.RegistrationRepository;
import com.tourneykit.modules.registration.repository.RegistrationUniqueClaimRepository;
import com.tourneykit.modules.registration.repository.TournamentAthleteRepository;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.registration.repository.TournamentRegistrationFieldRepository;
import com.tourneykit.modules.sport.entity.FieldDataType;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.entity.SportFieldTemplate;
import com.tourneykit.modules.sport.entity.UniqueScope;
import com.tourneykit.modules.sport.repository.SportFieldTemplateRepository;
import com.tourneykit.modules.sport.repository.SportRepository;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage 2 Verification: JPA Entity mappings (with Hibernate ddl-auto=validate),
 * Repositories, JOIN FETCH queries, Pessimistic Locking, active_guard updates,
 * and JSON serialization safety.
 */
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ActiveProfiles("test")
class SportRegistrationRepositoryIntegrationTest {

    @Autowired private SportRepository sportRepository;
    @Autowired private SportFieldTemplateRepository sportFieldTemplateRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private TournamentRepository tournamentRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TournamentEventRepository tournamentEventRepository;
    @Autowired private TournamentRegistrationFieldRepository fieldRepository;
    @Autowired private TournamentAthleteRepository athleteRepository;
    @Autowired private RegistrationRepository registrationRepository;
    @Autowired private RegistrationEntryRepository entryRepository;
    @Autowired private RegistrationEntryParticipantRepository participantRepository;
    @Autowired private RegistrationUniqueClaimRepository uniqueClaimRepository;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void seededSportsAndFieldTemplates_mapCleanlyThroughRepositories() {
        List<Sport> sports = sportRepository.findByActiveTrueOrderByIdAsc();
        assertThat(sports).hasSize(7);

        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();
        assertThat(football.isUsesJerseyNumber()).isTrue();
        assertThat(football.getJerseyMin()).isEqualTo(1);
        assertThat(football.getJerseyMax()).isEqualTo(99);
        assertThat(football.isAllowMultiEventDefault()).isFalse();

        List<SportFieldTemplate> fbTemplates = sportFieldTemplateRepository
                .findBySportIdAndActiveTrueOrderByScopeAscDisplayOrderAscIdAsc(football.getId());
        assertThat(fbTemplates).hasSize(6);
        assertThat(fbTemplates).anySatisfy(t -> {
            assertThat(t.getFieldKey()).isEqualTo("jersey_number");
            assertThat(t.getScope()).isEqualTo(FieldScope.PARTICIPANT);
            assertThat(t.getDataType()).isEqualTo(FieldDataType.NUMBER);
            assertThat(t.getUniqueScope()).isEqualTo(UniqueScope.TEAM);
        });

        Sport badminton = sportRepository.findByCodeIgnoreCase("BADMINTON").orElseThrow();
        assertThat(badminton.isUsesJerseyNumber()).isFalse();
        assertThat(badminton.isAllowMultiEventDefault()).isTrue();
    }

    @Test
    @Transactional
    void multiEventRegistrationEntities_persistQueryLockAndReleaseGuardsCleanly() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User organizer = userRepository.save(User.builder()
                .email("repo-org-" + suffix + "@test.vn")
                .passwordHash("hash")
                .fullName("Repo Organizer")
                .emailVerified(true)
                .build());

        Sport badminton = sportRepository.findByCodeIgnoreCase("BADMINTON").orElseThrow();

        Tournament tournament = tournamentRepository.save(Tournament.builder()
                .code("repo-bd-" + suffix)
                .inviteCode("TK-" + suffix.toUpperCase())
                .title("Giải Cầu Lông Repo Test")
                .sport(badminton.getName())
                .sportId(badminton.getId())
                .allowMultiEventRegistration(true)
                .maxEventsPerAthlete(3)
                .createdBy(organizer.getId())
                .build());

        TournamentEvent msEvent = tournamentEventRepository.save(TournamentEvent.builder()
                .tournamentId(tournament.getId())
                .eventCode("MS")
                .name("Đơn nam")
                .participationType(ParticipationType.INDIVIDUAL)
                .genderRule(GenderRule.MALE_ONLY)
                .minParticipants(1)
                .maxParticipants(1)
                .maxEntries(16)
                .displayOrder(1)
                .build());

        TournamentEvent mdEvent = tournamentEventRepository.save(TournamentEvent.builder()
                .tournamentId(tournament.getId())
                .eventCode("MD")
                .name("Đôi nam")
                .participationType(ParticipationType.PAIR)
                .genderRule(GenderRule.MALE_ONLY)
                .minParticipants(2)
                .maxParticipants(2)
                .maxEntries(16)
                .displayOrder(2)
                .build());

        // Verify pessimistic lock query returns events in ascending ID order
        List<TournamentEvent> locked = tournamentEventRepository.findAllByTournamentIdAndIdInForUpdate(
                tournament.getId(), List.of(mdEvent.getId(), msEvent.getId()));
        assertThat(locked).extracting(TournamentEvent::getId)
                .containsExactly(msEvent.getId(), mdEvent.getId());

        // Clone a field into tournament_registration_fields
        TournamentRegistrationField field = fieldRepository.save(TournamentRegistrationField.builder()
                .tournamentId(tournament.getId())
                .scope(FieldScope.ATHLETE_PROFILE)
                .fieldKey("dominant_hand")
                .label("Tay thuận")
                .dataType(FieldDataType.RADIO)
                .required(true)
                .enabled(true)
                .uniqueScope(UniqueScope.NONE)
                .optionsJson("[\"Tay phải\",\"Tay trái\"]")
                .displayOrder(10)
                .build());
        assertThat(fieldRepository.findByTournamentIdAndArchivedFalseAndEnabledTrueOrderByScopeAscDisplayOrderAscIdAsc(
                tournament.getId())).hasSize(1);

        // Create approved competitor in teams with new V4 columns
        Team singlesCompetitor = teamRepository.save(Team.builder()
                .tournamentId(tournament.getId())
                .eventId(msEvent.getId())
                .entryType(ParticipationType.INDIVIDUAL)
                .name("Nguyễn Quốc Hưng")
                .captainUserId(organizer.getId())
                .captainName("Nguyễn Quốc Hưng")
                .captainEmail("hung@test.vn")
                .registrationStatus("APPROVED")
                .attributesJson("{\"club\":\"Thủ Đức\"}")
                .build());
        assertThat(teamRepository.findByIdAndTournamentIdAndEventId(
                singlesCompetitor.getId(), tournament.getId(), msEvent.getId())).isPresent();

        // Athletes (EMAIL + ANONYMOUS)
        TournamentAthlete athlete1 = athleteRepository.save(TournamentAthlete.builder()
                .tournamentId(tournament.getId())
                .userId(organizer.getId())
                .fullName("Nguyễn Quốc Hưng")
                .identityType(AthleteIdentityType.EMAIL)
                .normalizedIdentity("email:hung@test.vn")
                .email("hung@test.vn")
                .gender("MALE")
                .dateOfBirth(LocalDate.of(2002, 5, 10))
                .profileAttributesJson("{\"dominant_hand\":\"Tay phải\"}")
                .build());

        TournamentAthlete partner = athleteRepository.save(TournamentAthlete.builder()
                .tournamentId(tournament.getId())
                .fullName("Trần Minh Khoa")
                .identityType(AthleteIdentityType.PHONE)
                .normalizedIdentity("phone:0909888777")
                .phone("0909888777")
                .gender("MALE")
                .build());

        // Registration + 2 Entries (MS approved + MD pending)
        Registration registration = registrationRepository.save(Registration.builder()
                .tournamentId(tournament.getId())
                .submittedByUserId(organizer.getId())
                .contactName("Nguyễn Quốc Hưng")
                .contactEmail("hung@test.vn")
                .status(RegistrationStatus.PARTIAL_APPROVED)
                .idempotencyKey("idem-" + suffix)
                .build());

        RegistrationEntry msEntry = entryRepository.save(RegistrationEntry.builder()
                .registrationId(registration.getId())
                .tournamentId(tournament.getId())
                .eventId(msEvent.getId())
                .teamId(singlesCompetitor.getId())
                .entryName("Nguyễn Quốc Hưng")
                .status(RegistrationEntryStatus.APPROVED)
                .build());

        RegistrationEntry mdEntry = entryRepository.save(RegistrationEntry.builder()
                .registrationId(registration.getId())
                .tournamentId(tournament.getId())
                .eventId(mdEvent.getId())
                .teamId(null)
                .entryName("Nguyễn Quốc Hưng / Trần Minh Khoa")
                .status(RegistrationEntryStatus.PENDING)
                .build());

        // Participants + snapshot
        participantRepository.saveAndFlush(RegistrationEntryParticipant.builder()
                .entryId(msEntry.getId())
                .tournamentId(tournament.getId())
                .eventId(msEvent.getId())
                .athleteId(athlete1.getId())
                .role(ParticipantRole.PLAYER)
                .athleteSnapshotJson("{\"fullName\":\"Nguyễn Quốc Hưng\"}")
                .build());

        participantRepository.saveAndFlush(RegistrationEntryParticipant.builder()
                .entryId(mdEntry.getId())
                .tournamentId(tournament.getId())
                .eventId(mdEvent.getId())
                .athleteId(athlete1.getId())
                .role(ParticipantRole.PLAYER)
                .athleteSnapshotJson("{\"fullName\":\"Nguyễn Quốc Hưng\"}")
                .build());

        participantRepository.saveAndFlush(RegistrationEntryParticipant.builder()
                .entryId(mdEntry.getId())
                .tournamentId(tournament.getId())
                .eventId(mdEvent.getId())
                .athleteId(partner.getId())
                .role(ParticipantRole.PARTNER)
                .athleteSnapshotJson("{\"fullName\":\"Trần Minh Khoa\"}")
                .build());

        assertThat(participantRepository.countByTournamentIdAndAthleteIdAndActiveGuard(
                tournament.getId(), athlete1.getId(), RegistrationEntryParticipant.ACTIVE_GUARD_VALUE))
                .isEqualTo(2L);

        // Unique claim + batch release
        uniqueClaimRepository.saveAndFlush(RegistrationUniqueClaim.builder()
                .tournamentId(tournament.getId())
                .entryId(mdEntry.getId())
                .uniqueScope(UniqueScope.EVENT)
                .scopeRefId(mdEvent.getId())
                .fieldKey("pair_code")
                .normalizedValue("td-01")
                .build());

        assertThat(uniqueClaimRepository.existsByTournamentIdAndUniqueScopeAndScopeRefIdAndFieldKeyAndNormalizedValueAndActiveGuard(
                tournament.getId(), UniqueScope.EVENT, mdEvent.getId(), "pair_code", "td-01",
                RegistrationUniqueClaim.ACTIVE_GUARD_VALUE)).isTrue();

        // Batch release active_guard on participants and claims (simulating REJECTED)
        assertThat(participantRepository.updateActiveGuardByEntryId(mdEntry.getId(), null)).isEqualTo(2);
        assertThat(uniqueClaimRepository.updateActiveGuardByEntryId(mdEntry.getId(), null)).isEqualTo(1);

        assertThat(participantRepository.existsByTournamentIdAndEventIdAndAthleteIdAndActiveGuard(
                tournament.getId(), mdEvent.getId(), athlete1.getId(), RegistrationEntryParticipant.ACTIVE_GUARD_VALUE))
                .isFalse();

        // Verify JOIN FETCH queries load without N+1 or LazyInitializationException
        List<RegistrationEntry> fetchedEntries =
                entryRepository.findAllWithEventAndRegistrationByTournamentId(tournament.getId());
        assertThat(fetchedEntries).hasSize(2);
        assertThat(fetchedEntries).allSatisfy(e -> {
            assertThat(e.getEvent()).isNotNull();
            assertThat(e.getRegistration()).isNotNull();
        });

        List<RegistrationEntryParticipant> fetchedParticipants =
                participantRepository.findAllWithAthleteByEntryIdIn(List.of(msEntry.getId(), mdEntry.getId()));
        assertThat(fetchedParticipants).hasSize(3);
        assertThat(fetchedParticipants).allSatisfy(p -> assertThat(p.getAthlete()).isNotNull());

        // Verify JSON serialization has zero circular reference loops
        String json = objectMapper.writeValueAsString(fetchedEntries.getFirst());
        assertThat(json).contains("entryName");
        assertThat(objectMapper.writeValueAsString(field)).contains("dominant_hand");
    }

    @Test
    @Transactional
    void duplicateActiveParticipantInSameEvent_throwsDataIntegrityViolation() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User organizer = userRepository.save(User.builder()
                .email("dup-org-" + suffix + "@test.vn")
                .passwordHash("hash")
                .fullName("Dup Org")
                .emailVerified(true)
                .build());
        Tournament tournament = tournamentRepository.save(Tournament.builder()
                .code("dup-t-" + suffix)
                .inviteCode("TK-D" + suffix.toUpperCase())
                .title("Dup Test")
                .sport("Cầu lông")
                .createdBy(organizer.getId())
                .build());
        TournamentEvent event = tournamentEventRepository.save(TournamentEvent.builder()
                .tournamentId(tournament.getId())
                .eventCode("MS")
                .name("Đơn nam")
                .participationType(ParticipationType.INDIVIDUAL)
                .build());
        TournamentAthlete athlete = athleteRepository.save(TournamentAthlete.builder()
                .tournamentId(tournament.getId())
                .fullName("VĐV A")
                .identityType(AthleteIdentityType.EMAIL)
                .normalizedIdentity("email:a@dup.vn")
                .email("a@dup.vn")
                .build());
        Registration reg = registrationRepository.save(Registration.builder()
                .tournamentId(tournament.getId())
                .contactName("VĐV A")
                .contactEmail("a@dup.vn")
                .build());
        RegistrationEntry entry = entryRepository.save(RegistrationEntry.builder()
                .registrationId(reg.getId())
                .tournamentId(tournament.getId())
                .eventId(event.getId())
                .entryName("VĐV A")
                .build());

        participantRepository.saveAndFlush(RegistrationEntryParticipant.builder()
                .entryId(entry.getId())
                .tournamentId(tournament.getId())
                .eventId(event.getId())
                .athleteId(athlete.getId())
                .athleteSnapshotJson("{\"fullName\":\"VĐV A\"}")
                .build());

        assertThatThrownBy(() -> participantRepository.saveAndFlush(RegistrationEntryParticipant.builder()
                .entryId(entry.getId())
                .tournamentId(tournament.getId())
                .eventId(event.getId())
                .athleteId(athlete.getId())
                .athleteSnapshotJson("{\"fullName\":\"VĐV A\"}")
                .build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
