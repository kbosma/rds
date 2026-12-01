package nl.puurkroatie.rds.bookerportal.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Dieetwensen in het boekerportaal via de echte API. De termijn hangt van de datum af: BK-2026-001 vertrekt
 * 1 juli 2026, dus met de standaard (14 dagen) was 16 juni de laatste wijzigdag. Het wijzigen zelf (binnen de
 * termijn) en de melding staan in BookerPortalDietaryServiceTest, met een vaste klok.
 */
class BookerPortalTravelerControllerTest extends AbstractBookerPortalControllerTest {

    private static final String TRAVELERS = "/api/booker-portal/travelers";
    private static final String INGE = "03000000-0000-0000-0000-000000000001";
    /** Reiziger van een andere boeking (BK-2026-002). */
    private static final String JEROEN = "03000000-0000-0000-0000-000000000003";

    @Test
    void booker_getsTheTravelersOfTheOwnBooking_withTheLastChangeDate() throws Exception {
        mockMvc.perform(get(TRAVELERS).header("Authorization", "Bearer " + bookerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastChangeDate").value("2026-06-16"))
                .andExpect(jsonPath("$.changeable").value(false))
                .andExpect(jsonPath("$.travelers", hasSize(2)))
                .andExpect(jsonPath("$.travelers[0].firstname").value("Daan"))
                .andExpect(jsonPath("$.travelers[0].travelerId").isNotEmpty())
                .andExpect(jsonPath("$.travelers[0].dietaryRequirements").isArray())
                // alleen wat het formulier nodig heeft
                .andExpect(jsonPath("$.travelers[0].birthdate").doesNotExist())
                .andExpect(jsonPath("$.travelers[0].tenantOrganization").doesNotExist());
    }

    @Test
    void booker_cannotChangeAfterTheLastChangeDate_returns400() throws Exception {
        mockMvc.perform(put(TRAVELERS + "/" + INGE + "/dietary")
                        .header("Authorization", "Bearer " + bookerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dietaryRequirements\":[\"gluten\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("tot en met 2026-06-16")));
    }

    // Andermans reiziger: 404, ook buiten de termijn (niets prijsgeven)
    @Test
    void booker_travelerOfAnotherBooking_returns404() throws Exception {
        mockMvc.perform(put(TRAVELERS + "/" + JEROEN + "/dietary")
                        .header("Authorization", "Bearer " + bookerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dietaryRequirements\":[\"gluten\"]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void booker_tooLongNotes_returns400() throws Exception {
        mockMvc.perform(put(TRAVELERS + "/" + INGE + "/dietary")
                        .header("Authorization", "Bearer " + bookerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dietaryNotes\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void employee_onThePortal_returns403() throws Exception {
        mockMvc.perform(get(TRAVELERS).header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isForbidden());
    }
}
