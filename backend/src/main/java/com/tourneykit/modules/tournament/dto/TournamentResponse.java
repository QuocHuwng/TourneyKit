package com.tourneykit.modules.tournament.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record TournamentResponse(
        Long id,
        String code,
        String inviteCode,
        String title,
        String sport,
        Long sportId,
        boolean allowMultiEventRegistration,
        int maxEventsPerAthlete,
        String description,
        String venueAddress,
        LocalDate startDate,
        LocalDate endDate,
        String visibility,
        String format,
        String status,
        LocalTime timeWindowStart,
        LocalTime timeWindowEnd,
        int matchDurationMinutes,
        int minRestMinutes,
        int maxMatchesPerDay,
        boolean locked,
        List<String> venues
) {}
