package com.tourneykit.modules.auth.dto;

public record AuthResponse(
        String accessToken,
        UserSummaryDto user
) {
    public record UserSummaryDto(
            Long id,
            String fullName,
            String email,
            String systemRole,
            String avatarUrl
    ) {}
}
