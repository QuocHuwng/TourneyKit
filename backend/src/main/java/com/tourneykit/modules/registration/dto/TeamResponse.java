package com.tourneykit.modules.registration.dto;

import java.util.List;

public record TeamResponse(
        Long id,
        Long tournamentId,
        String name,
        String captainName,
        String captainEmail,
        String registrationStatus,
        Integer seedNumber,
        Long groupId,
        List<PlayerDto> players
) {
    public record PlayerDto(
            Long id,
            String fullName,
            String jerseyNumber,
            String position,
            boolean captain
    ) {}
}
