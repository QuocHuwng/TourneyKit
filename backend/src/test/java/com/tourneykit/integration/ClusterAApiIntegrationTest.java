package com.tourneykit.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClusterAApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullClusterAFlowAuthVisibilityRbacAndTeamApproval() throws Exception {
        // 1. Unauthenticated /api/auth/me must be blocked
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isForbidden());

        // 2. Register Organizer & Captain (strong password: upper + lower + digit, >= 8 chars)
        String orgToken = registerAndGetToken("Nguyễn Quốc Hưng", "org-a@tourneykit.vn", "Secret123");
        String capToken = registerAndGetToken("Trần Minh Quân", "cap-a@tourneykit.vn", "Secret123");

        // 3. Organizer creates 1 PUBLIC tournament and 1 INTERNAL tournament
        JsonNode publicT = createTournament(orgToken, "Giải Cầu Lông Công Khai", "Cầu lông", "PUBLIC");
        JsonNode internalT = createTournament(orgToken, "Giải Bóng Đá Nội Bộ", "Bóng đá", "INTERNAL");

        long publicId = publicT.get("id").asLong();
        String publicInvite = publicT.get("inviteCode").asText();
        String internalCode = internalT.get("code").asText();

        // 4. Public discovery returns PUBLIC tournament only (hides INTERNAL)
        MvcResult discoveryRes = mockMvc.perform(get("/api/public/tournaments").param("sport", "Cầu lông"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Giải Cầu Lông Công Khai"))
                .andReturn();
        assertThat(discoveryRes.getResponse().getContentAsString()).doesNotContain("Giải Bóng Đá Nội Bộ");

        // 5. INTERNAL tournament is still viewable via direct /api/public/tournaments/{code}
        mockMvc.perform(get("/api/public/tournaments/" + internalCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.visibility").value("INTERNAL"));

        // 6. Captain cannot access Organizer Workspace -> 403 Forbidden
        mockMvc.perform(get("/api/tournaments/" + publicId)
                        .header("Authorization", "Bearer " + capToken))
                .andExpect(status().isForbidden());

        // 7. Captain registers a team + 2 players via invite code -> PENDING
        Map<String, Object> teamPayload = Map.of(
                "teamName", "FC Thunder",
                "captainName", "Trần Minh Quân",
                "captainEmail", "cap-a@tourneykit.vn",
                "players", List.of(
                        Map.of("fullName", "Trần Minh Quân", "jerseyNumber", "10", "position", "Đội trưởng", "captain", true),
                        Map.of("fullName", "Lê Hoàng Nam", "jerseyNumber", "7", "position", "Tiền vệ", "captain", false)
                )
        );
        MvcResult regRes = mockMvc.perform(post("/api/registrations/invite/" + publicInvite)
                        .header("Authorization", "Bearer " + capToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(teamPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.registrationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.players.length()").value(2))
                .andReturn();

        long teamId = objectMapper.readTree(regRes.getResponse().getContentAsString())
                .get("data").get("id").asLong();

        // 8. Captain cannot self-approve -> 403 Forbidden
        mockMvc.perform(post("/api/tournaments/" + publicId + "/teams/" + teamId + "/approve")
                        .header("Authorization", "Bearer " + capToken))
                .andExpect(status().isForbidden());

        // 9. Organizer approves team -> APPROVED & recorded in audit_logs
        mockMvc.perform(post("/api/tournaments/" + publicId + "/teams/" + teamId + "/approve")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registrationStatus").value("APPROVED"));

        mockMvc.perform(get("/api/tournaments/" + publicId + "/audit-logs")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void registerAndLoginRejectInvalidPayloadsWithFieldErrors() throws Exception {
        // Weak password + invalid email + short name -> 400 with fieldErrors map
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "A",
                                "email", "not-an-email",
                                "password", "12345"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.fullName").exists())
                .andExpect(jsonPath("$.data.email").exists())
                .andExpect(jsonPath("$.data.password").exists());

        // Login with invalid email & blank password -> 400 with fieldErrors map
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "sai-dinh-dang",
                                "password", ""
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.email").exists())
                .andExpect(jsonPath("$.data.password").exists());
    }

    @Test
    void registerWithEmailOtpFlowVerifiesAndCreatesAccount() throws Exception {
        String email = "otp-user@tourneykit.vn";

        // 1. Request OTP
        MvcResult otpRes = mockMvc.perform(post("/api/auth/register/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Lê Văn OTP",
                                "email", email,
                                "password", "StrongPass1"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.devOtpPreview").isString())
                .andReturn();

        String devOtp = objectMapper.readTree(otpRes.getResponse().getContentAsString())
                .get("data").get("devOtpPreview").asText();
        assertThat(devOtp).matches("\\d{6}");

        // 2. Wrong OTP must fail with 400
        String wrongOtp = devOtp.equals("000000") ? "111111" : "000000";
        mockMvc.perform(post("/api/auth/register/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "otpCode", wrongOtp
                        ))))
                .andExpect(status().isBadRequest());

        // 3. Correct OTP succeeds -> 201 Created + JWT
        mockMvc.perform(post("/api/auth/register/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "otpCode", devOtp
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.user.email").value(email));
    }

    @Test
    void forgotPasswordOtpFlowResetsPasswordAndAllowsNewLogin() throws Exception {
        String email = "forgot-user@tourneykit.vn";
        registerAndGetToken("Trần Quên Mật Khẩu", email, "OldPass123");

        // 1. Request reset OTP
        MvcResult otpRes = mockMvc.perform(post("/api/auth/forgot-password/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.devOtpPreview").isString())
                .andReturn();
        String resetOtp = objectMapper.readTree(otpRes.getResponse().getContentAsString())
                .get("data").get("devOtpPreview").asText();

        // 2. Wrong OTP fails with 400
        String wrongOtp = resetOtp.equals("000000") ? "111111" : "000000";
        mockMvc.perform(post("/api/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "otpCode", wrongOtp,
                                "newPassword", "NewPass456"
                        ))))
                .andExpect(status().isBadRequest());

        // 3. Correct OTP updates password
        mockMvc.perform(post("/api/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "otpCode", resetOtp,
                                "newPassword", "NewPass456"
                        ))))
                .andExpect(status().isOk());

        // 4. Old password fails (401), new password succeeds (200)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "OldPass123"
                        ))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "NewPass456"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString());
    }

    private String registerAndGetToken(String name, String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", name,
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }

    private JsonNode createTournament(String token, String title, String sport, String visibility) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", title,
                                "sport", sport,
                                "visibility", visibility,
                                "format", "GROUP_KNOCKOUT",
                                "venueNames", List.of("Sân A", "Sân B")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }
}
