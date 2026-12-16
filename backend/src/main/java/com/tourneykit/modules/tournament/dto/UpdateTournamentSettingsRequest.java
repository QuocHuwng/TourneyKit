package com.tourneykit.modules.tournament.dto;

public record UpdateTournamentSettingsRequest(
        String venueAddress,
        String visibility,
        String status,
        Boolean locked
) {}
