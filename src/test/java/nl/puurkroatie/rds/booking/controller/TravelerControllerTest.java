package nl.puurkroatie.rds.booking.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class TravelerControllerTest extends AbstractBookingControllerTest {

    // ADMIN: GET /api/travelers — geen BOOKING_READ authority → 403
    @Test
    void admin_findAll_returns403() throws Exception {
        String token = adminToken();

        mockMvc.perform(get("/api/travelers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // ADMIN: GET /api/travelers/{id} — geen BOOKING_READ authority → 403
    @Test
    void admin_findById_returns403() throws Exception {
        String token = adminToken();

        mockMvc.perform(get("/api/travelers/" + TRAVELER_PK_1)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // MANAGER: GET /api/travelers — alleen travelers van eigen organisatie
    @Test
    void manager_findAll_returnsOnlyOwnOrganizationTravelers() throws Exception {
        String token = managerToken();

        String response = mockMvc.perform(get("/api/travelers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode travelers = objectMapper.readTree(response);
        for (JsonNode traveler : travelers) {
            assert traveler.get("tenantOrganization").asText().equals(ORG_TECHPARTNER_ID.toString())
                    : "Manager should only see travelers from own organization";
        }
    }

    // MANAGER: GET /api/travelers/{id} andere org — 404
    @Test
    void manager_findById_otherOrganization_returns404() throws Exception {
        String token = managerToken();

        mockMvc.perform(get("/api/travelers/" + TRAVELER_PK_1)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    // MANAGER: POST /api/travelers — 201
    @Test
    void manager_createTraveler_returns201() throws Exception {
        String token = managerToken();

        String json = "{\"bookingId\":\"" + BOOKING_TP_4 + "\"," +
                "\"firstname\":\"Test\",\"prefix\":null,\"lastname\":\"Reiziger\"," +
                "\"gender\":\"" + GENDER_MAN + "\"," +
                "\"birthdate\":\"2010-05-15\",\"initials\":\"T.\"}";

        mockMvc.perform(post("/api/travelers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.firstname").value("Test"))
                .andExpect(jsonPath("$.tenantOrganization").value(ORG_TECHPARTNER_ID.toString()));
    }

    // MANAGER: POST /api/travelers met een ongeldige gender — 400 met een leesbare melding
    // (regressie: de frontend stuurde "F" -> kale "No enum constant ...Gender.F").
    @Test
    void manager_createTraveler_invalidGender_returns400WithAllowedValues() throws Exception {
        String token = managerToken();

        String json = "{\"bookingId\":\"" + BOOKING_TP_4 + "\"," +
                "\"firstname\":\"Test\",\"prefix\":null,\"lastname\":\"Reiziger\"," +
                "\"gender\":\"F\"," +
                "\"birthdate\":\"2010-05-15\",\"initials\":\"T.\"}";

        mockMvc.perform(post("/api/travelers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Invalid value 'F' for Gender. Allowed values: man, vrouw, anders"));
    }

    // --- dieetwensen ---

    private String createTravelerWithDiet(String token, String dietJson) throws Exception {
        String json = "{\"bookingId\":\"" + BOOKING_TP_4 + "\"," +
                "\"firstname\":\"Dieet\",\"lastname\":\"Reiziger\"" + dietJson + "}";
        return mockMvc.perform(post("/api/travelers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    // MANAGER: dieetwensen opslaan en teruglezen; volgorde van de vaste lijst, wie/wanneer ingevuld
    @Test
    void manager_createTraveler_withDietaryRequirements_returnsThemSortedWithSource() throws Exception {
        String token = managerToken();

        String body = createTravelerWithDiet(token,
                ",\"dietaryRequirements\":[\"noten\",\"VEGETARISCH\",\"gluten\"],\"dietaryNotes\":\"  geen sesamolie  \"");
        String id = objectMapper.readTree(body).get("travelerId").asText();

        mockMvc.perform(get("/api/travelers/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dietaryRequirements[0]").value("vegetarisch"))
                .andExpect(jsonPath("$.dietaryRequirements[1]").value("gluten"))
                .andExpect(jsonPath("$.dietaryRequirements[2]").value("noten"))
                .andExpect(jsonPath("$.dietaryNotes").value("geen sesamolie"))
                .andExpect(jsonPath("$.dietaryModifiedBy").value("employee"))
                .andExpect(jsonPath("$.dietaryModifiedAt").isNotEmpty());
    }

    // MANAGER: zonder dieetwensen geen wie/wanneer
    @Test
    void manager_createTraveler_withoutDietaryRequirements_hasNoDietarySource() throws Exception {
        String body = createTravelerWithDiet(managerToken(), "");

        JsonNode traveler = objectMapper.readTree(body);
        assert traveler.get("dietaryRequirements").isEmpty() : "Geen keuzes verwacht";
        assert traveler.get("dietaryModifiedBy").isNull() : "Geen bron verwacht zonder dieetwensen";
    }

    // MANAGER: dieetwensen bijwerken en weer leegmaken via PUT
    @Test
    void manager_updateTraveler_replacesAndClearsDietaryRequirements() throws Exception {
        String token = managerToken();
        String id = objectMapper.readTree(createTravelerWithDiet(token,
                ",\"dietaryRequirements\":[\"vegetarisch\",\"lactose\"]")).get("travelerId").asText();
        String base = "{\"bookingId\":\"" + BOOKING_TP_4 + "\",\"firstname\":\"Dieet\",\"lastname\":\"Reiziger\"";

        mockMvc.perform(put("/api/travelers/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(base + ",\"dietaryRequirements\":[\"halal\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantOrganization").value(ORG_TECHPARTNER_ID.toString()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.dietaryRequirements.length()").value(1))
                .andExpect(jsonPath("$.dietaryRequirements[0]").value("halal"));

        mockMvc.perform(put("/api/travelers/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(base + ",\"dietaryRequirements\":[]}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/travelers/" + id).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.dietaryRequirements.length()").value(0));
    }

    // MANAGER: onbekende keuze → 400 met de toegestane waarden
    @Test
    void manager_createTraveler_unknownDietaryRequirement_returns400() throws Exception {
        String json = "{\"bookingId\":\"" + BOOKING_TP_4 + "\",\"firstname\":\"Dieet\",\"lastname\":\"Reiziger\"," +
                "\"dietaryRequirements\":[\"paleo\"]}";

        mockMvc.perform(post("/api/travelers")
                        .header("Authorization", "Bearer " + managerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Invalid value 'paleo' for DietaryRequirement")));
    }

    // MANAGER: toelichting langer dan 500 tekens → 400
    @Test
    void manager_createTraveler_tooLongDietaryNotes_returns400() throws Exception {
        String json = "{\"bookingId\":\"" + BOOKING_TP_4 + "\",\"firstname\":\"Dieet\",\"lastname\":\"Reiziger\"," +
                "\"dietaryNotes\":\"" + "x".repeat(501) + "\"}";

        mockMvc.perform(post("/api/travelers")
                        .header("Authorization", "Bearer " + managerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }

    // MANAGER: DELETE /api/travelers/{id} andere org — 403
    @Test
    void manager_deleteTraveler_otherOrganization_returns403() throws Exception {
        String token = managerToken();

        mockMvc.perform(delete("/api/travelers/" + TRAVELER_PK_1)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // EMPLOYEE: GET /api/travelers — alleen travelers van eigen organisatie
    @Test
    void employee_findAll_returnsOnlyOwnOrganizationTravelers() throws Exception {
        String token = employeeToken();

        String response = mockMvc.perform(get("/api/travelers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode travelers = objectMapper.readTree(response);
        for (JsonNode traveler : travelers) {
            assert traveler.get("tenantOrganization").asText().equals(ORG_PUURKROATIE_ID.toString())
                    : "Employee should only see travelers from own organization";
        }
    }

    // EMPLOYEE: GET /api/travelers/{id} eigen org — 200
    @Test
    void employee_findById_ownOrganization_returns200() throws Exception {
        String token = employeeToken();

        mockMvc.perform(get("/api/travelers/" + TRAVELER_PK_1)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.travelerId").value(TRAVELER_PK_1.toString()));
    }

    // EMPLOYEE: GET /api/travelers/{id} andere org — 404
    @Test
    void employee_findById_otherOrganization_returns404() throws Exception {
        String token = employeeToken();

        mockMvc.perform(get("/api/travelers/" + TRAVELER_TP_5)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    // EMPLOYEE: POST /api/travelers — 201 (heeft BOOKING_WRITE)
    @Test
    void employee_createTraveler_returns201() throws Exception {
        String token = employeeToken();

        String json = "{\"bookingId\":\"" + BOOKING_PK_1 + "\"," +
                "\"firstname\":\"Emp\",\"prefix\":null,\"lastname\":\"Reiziger\"," +
                "\"gender\":\"" + GENDER_MAN + "\"," +
                "\"birthdate\":\"2012-08-20\",\"initials\":\"E.\"}";

        mockMvc.perform(post("/api/travelers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.firstname").value("Emp"))
                .andExpect(jsonPath("$.tenantOrganization").value(ORG_PUURKROATIE_ID.toString()));
    }

    // EMPLOYEE: DELETE /api/travelers/{id} andere org — 403
    @Test
    void employee_deleteTraveler_otherOrganization_returns403() throws Exception {
        String token = employeeToken();

        mockMvc.perform(delete("/api/travelers/" + TRAVELER_TP_5)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // Ongeauthenticeerd: GET /api/travelers — 401
    @Test
    void unauthenticated_findAll_returns401() throws Exception {
        mockMvc.perform(get("/api/travelers"))
                .andExpect(status().isUnauthorized());
    }

    // MANAGER: POST /api/travelers op een boeking van een andere organisatie — 403
    @Test
    void manager_createTraveler_forBookingOfOtherOrganization_returns403() throws Exception {
        String json = "{\"bookingId\":\"" + BOOKING_PK_1 + "\"," +
                "\"firstname\":\"Indringer\",\"prefix\":null,\"lastname\":\"Test\"," +
                "\"gender\":\"" + GENDER_MAN + "\"}";

        mockMvc.perform(post("/api/travelers")
                        .header("Authorization", "Bearer " + managerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isForbidden());
    }

    // MANAGER: PUT eigen reiziger verplaatsen naar een boeking van een andere organisatie — 403
    @Test
    void manager_updateTraveler_moveToBookingOfOtherOrganization_returns403() throws Exception {
        String json = "{\"bookingId\":\"" + BOOKING_PK_1 + "\"," +
                "\"firstname\":\"Verplaatst\",\"prefix\":null,\"lastname\":\"Test\"," +
                "\"gender\":\"" + GENDER_MAN + "\"}";

        mockMvc.perform(put("/api/travelers/" + TRAVELER_TP_5)
                        .header("Authorization", "Bearer " + managerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isForbidden());
    }
}
