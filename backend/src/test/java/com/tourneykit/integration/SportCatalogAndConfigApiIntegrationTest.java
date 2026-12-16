package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.modules.registration.entity.Registration;
import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.registration.repository.RegistrationRepository;
import com.tourneykit.modules.registration.repository.TournamentRegistrationFieldRepository;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.repository.SportFieldTemplateRepository;
import com.tourneykit.modules.sport.repository.SportRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SportCatalogAndConfigApiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SportRepository sportRepository;
    @Autowired private SportFieldTemplateRepository sportFieldTemplateRepository;
    @Autowired private TournamentRegistrationFieldRepository fieldRepository;
    @Autowired private RegistrationRepository registrationRepository;

    private String registerAndGetToken(String email, String fullName) throws Exception {
        String body = """
                {"email":"%s","password":"Password@123","fullName":"%s"}
                """.formatted(email, fullName);
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    private String loginAdminAndGetToken() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@tourneykit.vn","password":"Admin@123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    @Test
    void publicSportCatalogAndAdminCreateSport_workWithProperRbac() throws Exception {
        Sport badminton = sportRepository.findByCodeIgnoreCase("BADMINTON").orElseThrow();
        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();

        // Public list active sports (at least 7 seeded)
        mockMvc.perform(get("/api/public/sports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(7)));

        // Public detail + participation types + filtered templates
        mockMvc.perform(get("/api/public/sports/" + badminton.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("BADMINTON"))
                .andExpect(jsonPath("$.data.allowMultiEventDefault").value(true))
                .andExpect(jsonPath("$.data.defaultEvents.length()").value(5))
                .andExpect(jsonPath("$.data.fieldTemplates.length()").value(4));

        mockMvc.perform(get("/api/public/sports/" + badminton.getId() + "/participation-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("INDIVIDUAL"))
                .andExpect(jsonPath("$.data[1]").value("PAIR"));

        mockMvc.perform(get("/api/public/sports/" + football.getId() + "/field-templates")
                        .param("scope", "PARTICIPANT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        // Normal user cannot call /api/admin/sports
        String normalToken = registerAndGetToken("user-" + UUID.randomUUID() + "@test.vn", "Normal User");
        String newSportPayload = """
                {
                  "code": "TABLE_TENNIS_%s",
                  "name": "Bóng bàn",
                  "supportedParticipationTypes": ["INDIVIDUAL", "PAIR"],
                  "allowMultiEventDefault": true,
                  "usesJerseyNumber": false,
                  "defaultEvents": [
                    {"eventCode":"MS","name":"Đơn nam","participationType":"INDIVIDUAL","genderRule":"MALE_ONLY","minParticipants":1,"maxParticipants":1}
                  ]
                }
                """.formatted(UUID.randomUUID().toString().substring(0, 6).toUpperCase());

        mockMvc.perform(post("/api/admin/sports")
                        .header("Authorization", "Bearer " + normalToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newSportPayload))
                .andExpect(status().isForbidden());

        // Admin CAN create new sport dynamically
        String adminToken = loginAdminAndGetToken();
        MvcResult createdSportRes = mockMvc.perform(post("/api/admin/sports")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newSportPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Bóng bàn"))
                .andReturn();
        Long createdSportId = objectMapper.readTree(createdSportRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        // Clean up test sport to keep shared H2 test catalog isolated
        sportRepository.deleteById(createdSportId);
    }

    @Test
    void organizerAutoCloneFieldManagementValidationAndOwnershipRbac_workEndToEnd() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String ownerToken = registerAndGetToken("owner-" + suffix + "@test.vn", "Owner BTC");
        String outsiderToken = registerAndGetToken("outsider-" + suffix + "@test.vn", "Outsider");
        String adminToken = loginAdminAndGetToken();

        Sport badminton = sportRepository.findByCodeIgnoreCase("BADMINTON").orElseThrow();

        // 1. Create Badminton tournament using sportId -> auto-clones 5 events + 4 fields
        MvcResult createRes = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Giải Cầu Lông AutoClone %s",
                                  "sportId": %d,
                                  "visibility": "PUBLIC",
                                  "format": "KNOCKOUT"
                                }
                                """.formatted(suffix, badminton.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sportId").value(badminton.getId()))
                .andExpect(jsonPath("$.data.allowMultiEventRegistration").value(true))
                .andReturn();

        Long tournamentId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 2. Outsider blocked with 403, Admin & Owner allowed with 200
        mockMvc.perform(get("/api/tournaments/" + tournamentId + "/registration-config")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/tournaments/" + tournamentId + "/registration-config")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.events.length()").value(5))
                .andExpect(jsonPath("$.data.fields.length()").value(4));

        // 3. Organizer edits cloned field label; re-running auto-clone MUST NOT overwrite edit or mutate master template
        JsonNode configJson = objectMapper.readTree(mockMvc.perform(
                        get("/api/tournaments/" + tournamentId + "/registration-config")
                                .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");

        Long dominantHandFieldId = null;
        Long firstEventId = configJson.path("events").get(0).path("id").asLong();
        for (JsonNode f : configJson.path("fields")) {
            if ("dominant_hand".equals(f.path("fieldKey").asText())) {
                dominantHandFieldId = f.path("id").asLong();
            }
        }
        assertThat(dominantHandFieldId).isNotNull();

        mockMvc.perform(put("/api/tournaments/" + tournamentId + "/registration-config/fields/" + dominantHandFieldId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "label": "Tay cầm vợt",
                                  "required": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.label").value("Tay cầm vợt"));

        // Re-trigger auto-clone (full + event-specific): 0 duplicates, organizer label preserved
        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/registration-config/auto-clone")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clonedEvents").value(0))
                .andExpect(jsonPath("$.data.skippedEvents").value(5))
                .andExpect(jsonPath("$.data.clonedFields").value(0))
                .andExpect(jsonPath("$.data.skippedFields").value(4));

        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/registration-config/auto-clone")
                        .param("eventId", String.valueOf(firstEventId))
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clonedFields").value(0));

        assertThat(fieldRepository.findById(dominantHandFieldId).orElseThrow().getLabel())
                .isEqualTo("Tay cầm vợt");
        assertThat(sportFieldTemplateRepository
                .findBySportIdAndScopeAndFieldKey(badminton.getId(),
                        com.tourneykit.modules.sport.entity.FieldScope.ATHLETE_PROFILE, "dominant_hand")
                .orElseThrow().getLabel())
                .isEqualTo("Tay thuận");

        // 4. Event participationType validation: TEAM is NOT supported by Badminton
        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/registration-config/events")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventCode": "TEAM_BAD",
                                  "name": "Đồng đội sai",
                                  "participationType": "TEAM",
                                  "minParticipants": 5,
                                  "maxParticipants": 10
                                }
                                """))
                .andExpect(status().isBadRequest());

        // 5. Custom field validation (SELECT without options -> 400; uniqueScope=TEAM on ENTRY -> 400)
        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/registration-config/fields")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope": "ATHLETE_PROFILE",
                                  "fieldKey": "bad_select",
                                  "label": "Chọn sai",
                                  "dataType": "SELECT",
                                  "required": false
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/registration-config/fields")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope": "ENTRY",
                                  "fieldKey": "bad_unique",
                                  "label": "Unique sai",
                                  "dataType": "TEXT",
                                  "required": false,
                                  "uniqueScope": "TEAM"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Create valid custom field + toggle + reorder
        MvcResult customFieldRes = mockMvc.perform(post("/api/tournaments/" + tournamentId + "/registration-config/fields")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope": "ATHLETE_PROFILE",
                                  "fieldKey": "student_code",
                                  "label": "Mã sinh viên",
                                  "dataType": "TEXT",
                                  "required": true,
                                  "uniqueScope": "TOURNAMENT",
                                  "displayOrder": 50
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.uniqueScope").value("TOURNAMENT"))
                .andReturn();
        Long customFieldId = objectMapper.readTree(customFieldRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(patch("/api/tournaments/" + tournamentId + "/registration-config/fields/" + customFieldId + "/toggle")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        mockMvc.perform(patch("/api/tournaments/" + tournamentId + "/registration-config/fields/reorder")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"fieldId":%d,"displayOrder":1}]}
                                """.formatted(customFieldId)))
                .andExpect(status().isOk());

        // 6. Post-registration guard: once a registration exists, changing dataType -> 409, delete -> soft archive
        registrationRepository.save(Registration.builder()
                .tournamentId(tournamentId)
                .contactName("VĐV Test")
                .contactEmail("vdv@test.vn")
                .build());

        mockMvc.perform(put("/api/tournaments/" + tournamentId + "/registration-config/fields/" + customFieldId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "label": "Mã sinh viên",
                                  "dataType": "NUMBER"
                                }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/tournaments/" + tournamentId + "/registration-config/fields/" + customFieldId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        TournamentRegistrationField archivedField = fieldRepository.findById(customFieldId).orElseThrow();
        assertThat(archivedField.isArchived()).isTrue();
        assertThat(archivedField.isEnabled()).isFalse();
    }
}
