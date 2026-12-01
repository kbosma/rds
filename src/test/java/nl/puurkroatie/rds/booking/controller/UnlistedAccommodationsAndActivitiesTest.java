package nl.puurkroatie.rds.booking.controller;

import com.fasterxml.jackson.databind.JsonNode;
import nl.puurkroatie.rds.booking.repository.AccommodationAddressRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Losse accommodaties en activiteiten (V30): wie een boeking bewerkt maakt ze aan (EMPLOYEE heeft geen
 * ACCOMMODATION_CREATE/ACTIVITY_CREATE), ze staan niet in de lijst, en alleen wie accommodaties/activiteiten mag
 * toevoegen neemt ze op in de lijst (een accommodatie dan met verplichte code). Plus: boekingsregel zonder leverancier
 * en het telefoonnummer van een leverancier.
 */
class UnlistedAccommodationsAndActivitiesTest extends AbstractBookingControllerTest {

    /** BK-2026-001, organisatie Puurkroatie (die van de EMPLOYEE maria.jansen). */
    private static final UUID BOOKING_PK_1 = UUID.fromString("01000000-0000-0000-0000-000000000001");

    @Autowired
    private AccommodationAddressRepository accommodationAddressRepository;

    private JsonNode postJson(String url, String token, String json, int expectedStatus) throws Exception {
        String body = mockMvc.perform(post(url).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return body.isEmpty() ? null : objectMapper.readTree(body);
    }

    private static final String UNLISTED_VILLA = """
            {"name":"Villa Mare","addresses":[{"street":"Obala","housenumber":12,"postalcode":"52210",
             "city":"Rovinj","country":"Kroatië","addressrole":"accommodatie"}]}""";

    // --- accommodaties ---

    @Test
    void employee_createsUnlistedAccommodation_withAddress_notInTheList() throws Exception {
        String token = employeeToken();
        JsonNode created = postJson("/api/accommodations/unlisted", token, UNLISTED_VILLA, 201);
        UUID id = UUID.fromString(created.get("accommodationId").asText());

        assertEquals(false, created.get("listed").asBoolean());
        assertEquals(true, created.get("key").isNull());
        assertEquals(1, accommodationAddressRepository.findByAccommodationAccommodationIdIn(java.util.List.of(id)).size());
        mockMvc.perform(get("/api/accommodations").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", not(hasItem("Villa Mare"))));
        mockMvc.perform(get("/api/accommodations/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listed").value(false));
    }

    @Test
    void employee_cannotAddAnAccommodationToTheList() throws Exception {
        String token = employeeToken();
        String id = postJson("/api/accommodations/unlisted", token, UNLISTED_VILLA, 201).get("accommodationId").asText();

        mockMvc.perform(put("/api/accommodations/" + id + "/listed").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"ACC-X\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void manager_addsUnlistedAccommodationToTheList_onlyWithACode() throws Exception {
        String token = managerToken();
        String id = postJson("/api/accommodations/unlisted", token, "{\"name\":\"Pension Lika\"}", 201)
                .get("accommodationId").asText();

        mockMvc.perform(put("/api/accommodations/" + id + "/listed").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"  \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/accommodations/" + id + "/listed").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"ACC-LIK-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listed").value(true))
                .andExpect(jsonPath("$.key").value("ACC-LIK-001"));
        mockMvc.perform(get("/api/accommodations").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[*].name", hasItem("Pension Lika")));
    }

    @Test
    void manager_listedAccommodationWithoutCode_returns400() throws Exception {
        postJson("/api/accommodations", managerToken(), "{\"name\":\"Zonder code\"}", 400);
    }

    // --- activiteiten ---

    @Test
    void employee_createsUnlistedActivity_notInTheList_andCannotListIt() throws Exception {
        String token = employeeToken();
        JsonNode created = postJson("/api/activities/unlisted", token,
                "{\"name\":\"Kookles bij Ana\",\"description\":\"thuis\",\"activityType\":\"tour\"}", 201);
        String id = created.get("activityId").asText();

        assertEquals(false, created.get("listed").asBoolean());
        mockMvc.perform(get("/api/activities").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[*].name", not(hasItem("Kookles bij Ana"))));
        mockMvc.perform(put("/api/activities/" + id + "/listed").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void manager_addsUnlistedActivityToTheList() throws Exception {
        String token = managerToken();
        String id = postJson("/api/activities/unlisted", token, "{\"name\":\"Wijnproeverij\",\"activityType\":\"excursie\"}", 201)
                .get("activityId").asText();

        mockMvc.perform(put("/api/activities/" + id + "/listed").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listed").value(true));
        mockMvc.perform(get("/api/activities").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[*].name", hasItem("Wijnproeverij")));
    }

    @Test
    void unlistedActivity_withoutType_returns400() throws Exception {
        postJson("/api/activities/unlisted", employeeToken(), "{\"name\":\"Zonder type\"}", 400);
    }

    // --- boekingsregel en leverancier ---

    @Test
    void employee_bookingLineWithUnlistedAccommodation_andNoSupplier() throws Exception {
        String token = employeeToken();
        String accommodationId = postJson("/api/accommodations/unlisted", token, UNLISTED_VILLA, 201)
                .get("accommodationId").asText();

        JsonNode line = postJson("/api/booking-lines", token, """
                {"bookingId":"%s","accommodationId":"%s","fromDate":"2027-05-01","untilDate":"2027-05-04","price":450}"""
                .formatted(BOOKING_PK_1, accommodationId), 201);

        assertEquals(true, line.get("supplierId").isNull());
        assertEquals("Villa Mare", line.get("accommodationName").asText());
        assertEquals(false, line.get("accommodationListed").asBoolean());
    }

    @Test
    void manager_supplierWithTelephone() throws Exception {
        String token = managerToken();
        JsonNode created = postJson("/api/suppliers", token,
                "{\"key\":\"SUP-TEL\",\"name\":\"Bel Me\",\"telephone\":\"+385 52 123 456\"}", 201);

        mockMvc.perform(get("/api/suppliers/" + created.get("supplierId").asText()).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.telephone").value("+385 52 123 456"));
    }
}
