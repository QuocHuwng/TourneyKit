package com.tourneykit.modules.registration.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record RegisterTeamRequest(
        @NotBlank(message = "Tên đội không được để trống")
        @Size(max = 150)
        String teamName,

        @NotBlank(message = "Tên đội trưởng không được để trống")
        @Size(max = 150)
        String captainName,

        @NotBlank(message = "Email đội trưởng không được để trống")
        @Email(message = "Email không hợp lệ")
        String captainEmail,

        @Valid
        List<PlayerInput> players
) {
    public record PlayerInput(
            @NotBlank(message = "Tên thành viên không được trống")
            String fullName,
            String jerseyNumber,
            String position,
            Boolean captain
    ) {}
}
