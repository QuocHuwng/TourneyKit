package com.tourneykit.modules.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OtpRequestResponse(
        String email,
        int expiresInSeconds,
        int resendCooldownSeconds,
        boolean sentViaSmtp,
        String devOtpPreview
) {}
