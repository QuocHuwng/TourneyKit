package com.tourneykit.modules.tournament.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record CreateTournamentRequest(
        @NotBlank(message = "Tên giải không được để trống")
        @Size(max = 200)
        String title,

        @Size(max = 60)
        String sport,

        Long sportId,
        Boolean allowMultiEventRegistration,

        @Min(1) @Max(20)
        Integer maxEventsPerAthlete,

        String description,
        String venueAddress,
        LocalDate startDate,
        LocalDate endDate,
        String visibility,
        String format,
        List<String> venueNames,
        LocalTime timeWindowStart,
        LocalTime timeWindowEnd,

        @Min(10) @Max(240)
        Integer matchDurationMinutes,

        @Min(0) @Max(240)
        Integer minRestMinutes,

        @Min(1) @Max(10)
        Integer maxMatchesPerDay,

        Integer pointsWin,
        Integer pointsDraw,
        Integer pointsLoss
) {}
