package com.tourneykit.modules.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.registration.repository.TournamentRegistrationFieldRepository;
import com.tourneykit.modules.registration.service.TournamentConfigCloneService;
import com.tourneykit.modules.registration.service.TournamentConfigCloneService.CloneSummary;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.DefaultEventTemplateDto;
import com.tourneykit.modules.sport.entity.FieldDataType;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.entity.SportFieldTemplate;
import com.tourneykit.modules.sport.entity.UniqueScope;
import com.tourneykit.modules.sport.repository.SportFieldTemplateRepository;
import com.tourneykit.modules.sport.service.SportCatalogService;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TournamentConfigCloneServiceTest {

    @Mock private TournamentRepository tournamentRepository;
    @Mock private SportCatalogService sportCatalogService;
    @Mock private SportFieldTemplateRepository sportFieldTemplateRepository;
    @Mock private TournamentEventRepository tournamentEventRepository;
    @Mock private TournamentRegistrationFieldRepository fieldRepository;

    @InjectMocks
    private TournamentConfigCloneService cloneService;

    @Test
    void cloneFromSport_skipsExistingEventsAndFieldsWithoutOverwriting() {
        Tournament tournament = Tournament.builder().id(10L).sportId(4L).title("Badminton").sport("Cầu lông").build();
        Sport badminton = Sport.builder().id(4L).code("BADMINTON").name("Cầu lông").build();

        DefaultEventTemplateDto ev1 = new DefaultEventTemplateDto("MS", "Đơn nam", ParticipationType.INDIVIDUAL, GenderRule.MALE_ONLY, 1, 1);
        DefaultEventTemplateDto ev2 = new DefaultEventTemplateDto("MD", "Đôi nam", ParticipationType.PAIR, GenderRule.MALE_ONLY, 2, 2);

        SportFieldTemplate t1 = SportFieldTemplate.builder()
                .id(101L).sportId(4L).scope(FieldScope.ATHLETE_PROFILE).fieldKey("dominant_hand")
                .label("Tay thuận").dataType(FieldDataType.RADIO).required(true).uniqueScope(UniqueScope.NONE).build();
        SportFieldTemplate t2 = SportFieldTemplate.builder()
                .id(102L).sportId(4L).scope(FieldScope.ATHLETE_PROFILE).fieldKey("club_name")
                .label("CLB").dataType(FieldDataType.TEXT).required(false).uniqueScope(UniqueScope.NONE).build();

        when(sportCatalogService.parseParticipationTypes(badminton))
                .thenReturn(List.of(ParticipationType.INDIVIDUAL, ParticipationType.PAIR));
        when(sportCatalogService.parseDefaultEvents(badminton)).thenReturn(List.of(ev1, ev2));
        when(tournamentEventRepository.existsByTournamentIdAndEventCodeIgnoreCase(10L, "MS")).thenReturn(true);
        when(tournamentEventRepository.existsByTournamentIdAndEventCodeIgnoreCase(10L, "MD")).thenReturn(false);

        when(sportFieldTemplateRepository.findBySportIdAndActiveTrueOrderByScopeAscDisplayOrderAscIdAsc(4L))
                .thenReturn(List.of(t1, t2));
        when(fieldRepository.existsByTournamentIdAndScopeAndFieldKeyIgnoreCase(10L, FieldScope.ATHLETE_PROFILE, "dominant_hand"))
                .thenReturn(true);
        when(fieldRepository.existsByTournamentIdAndScopeAndFieldKeyIgnoreCase(10L, FieldScope.ATHLETE_PROFILE, "club_name"))
                .thenReturn(false);

        CloneSummary summary = cloneService.cloneFromSport(tournament, badminton, true);

        assertThat(summary.clonedEvents()).isEqualTo(1);
        assertThat(summary.skippedEvents()).isEqualTo(1);
        assertThat(summary.clonedFields()).isEqualTo(1);
        assertThat(summary.skippedFields()).isEqualTo(1);
        verify(tournamentEventRepository, times(1)).save(any(TournamentEvent.class));
        verify(fieldRepository, times(1)).save(any(TournamentRegistrationField.class));
    }

    @Test
    void cloneForEvent_rejectsUnsupportedParticipationType() {
        Tournament tournament = Tournament.builder().id(10L).sportId(4L).build();
        Sport badminton = Sport.builder().id(4L).code("BADMINTON").name("Cầu lông").build();
        TournamentEvent invalidEvent = TournamentEvent.builder()
                .id(99L).tournamentId(10L).participationType(ParticipationType.TEAM).build();

        when(tournamentRepository.findById(10L)).thenReturn(Optional.of(tournament));
        when(sportCatalogService.requireActiveSport(4L)).thenReturn(badminton);
        when(tournamentEventRepository.findByIdAndTournamentId(99L, 10L)).thenReturn(Optional.of(invalidEvent));
        when(sportCatalogService.parseParticipationTypes(badminton))
                .thenReturn(List.of(ParticipationType.INDIVIDUAL, ParticipationType.PAIR));

        assertThatThrownBy(() -> cloneService.cloneForEvent(10L, 99L))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("không được hỗ trợ");
        verify(fieldRepository, never()).save(any());
    }
}
