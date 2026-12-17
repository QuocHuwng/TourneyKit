package com.tourneykit.modules.ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.ai")
@Getter
@Setter
public class AiProperties {

    private boolean enabled = true;
    private String apiKey = "";
    private String model = "gemini-3.5-flash-lite";
    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
    private int timeoutSeconds = 20;
    private int maxInputChars = 2000;
    private int maxOutputTokens = 1024;
    private int maxRequestsPerUserPerHour = 30;
    private int maxRequestsPerTournamentPerDay = 200;
    private long maxDailyTokensPerTournament = 150_000L;

    public boolean isApiKeyConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
