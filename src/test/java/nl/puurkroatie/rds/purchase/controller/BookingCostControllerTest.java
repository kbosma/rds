package nl.puurkroatie.rds.purchase.controller;

import com.fasterxml.jackson.databind.JsonNode;
import nl.puurkroatie.rds.booking.controller.AbstractBookingControllerTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Inkoop vastleggen (fase 1): inkoopposten, bevestigen met dekkingswaarschuwing, termijnen, handmatig betaald zetten
 * met bewijs, het logboek van prijswijzigingen en het controle-overzicht. Plus de rechten per rol en organisatie.
 *
 * Testdata: BK-2026-001 (Puurkroatie, medewerker maria.jansen) heeft € 2.450 van de boeker ontvangen; BK-2026-004
 * (TechPartner, manager pieter.degroot) nog niets.
 */
class BookingCostControllerTest extends AbstractBookingControllerTest {

    private static final UUID LINE_PK_1 = UUID.fromString("0b000000-0000-0000-0000-000000000001");
    private static final UUID LINE_TP_6 = UUID.fromString("0b000000-0000-0000-0000-000000000006");
    private static final UUID ACTIVITY_PK_1 = UUID.fromString("0d000000-0000-0000-0000-000000000001");

    // ---------------------------------------------------------------------------------------------------------------
    // Hulpjes
    // ---------------------------------------------------------------------------------------------------------------

    private ResultActions postJson(String token, String url, String json) throws Exception {
        return mockMvc.perform(post(url).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions putJson(String token, String url, String json) throws Exception {
        return mockMvc.perform(put(url).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private JsonNode createOnAccount(String token, UUID bookingId, UUID lineId, UUID supplierId, String price) throws Exception {
        String body = "{\"bookingId\":\"" + bookingId + "\",\"bookingLineId\":\"" + lineId + "\",\"supplierId\":\""
                + supplierId + "\",\"description\":\"Villa\",\"purchaseMethod\":\"on_account\",\"purchasePrice\":" + price
                + ",\"supplierReference\":\"RES-1\"}";
        return json(postJson(token, "/api/booking-costs", body).andExpect(status().isCreated()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Op rekening: aanmaken, bevestigen, betalen
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void employee_createOnAccount_isEstimatedWithoutInstallments() throws Exception {
        JsonNode cost = createOnAccount(employeeToken(), BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "1000.00");

        assertEquals("estimated", cost.get("priceStatus").asText());
        assertEquals("accommodatie", cost.get("category").asText(), "Soort volgt uit de boekingsregel");
        assertEquals(0, cost.get("installments").size());
        assertEquals(ORG_PUURKROATIE_ID.toString(), cost.get("tenantOrganization").asText());
    }

    @Test
    void confirm_withEnoughReceived_createsDefaultInstallmentAwaitingInvoice() throws Exception {
        String token = employeeToken();
        JsonNode cost = createOnAccount(token, BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "1000.00");
        String id = cost.get("bookingCostId").asText();

        mockMvc.perform(get("/api/booking-costs/" + id + "/coverage-check").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warning").value(false))
                .andExpect(jsonPath("$.receivedFromBooker").value(2450.00));

        mockMvc.perform(put("/api/booking-costs/" + id + "/confirm").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceStatus").value("confirmed"))
                .andExpect(jsonPath("$.defaultScheduleUsed").value(true))
                .andExpect(jsonPath("$.coverageAcknowledgedAt").doesNotExist())
                .andExpect(jsonPath("$.installments", hasSize(1)))
                .andExpect(jsonPath("$.installments[0].kind").value("full"))
                .andExpect(jsonPath("$.installments[0].amount").value(1000.00))
                .andExpect(jsonPath("$.installments[0].awaitingInvoice").value(true))
                .andExpect(jsonPath("$.installments[0].invoiceOffsetDays").value(30))
                .andExpect(jsonPath("$.installments[0].status").value("awaiting_invoice"));
    }

    @Test
    void confirm_withoutCoverage_warnsUntilAcknowledged() throws Exception {
        String token = managerToken();
        JsonNode cost = createOnAccount(token, BOOKING_TP_4, LINE_TP_6, SUPPLIER_TP_3, "1200.00");
        String id = cost.get("bookingCostId").asText();

        mockMvc.perform(put("/api/booking-costs/" + id + "/confirm").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/booking-costs/" + id + "/confirm?acknowledgeCoverage=true")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceStatus").value("confirmed"))
                .andExpect(jsonPath("$.coverageAcknowledgedAt").exists())
                .andExpect(jsonPath("$.coverageAcknowledgedBy").exists());
    }

    @Test
    void confirm_usesSupplierPaymentSchedule() throws Exception {
        String token = managerToken();
        putJson(token, "/api/suppliers/" + SUPPLIER_TP_3 + "/payment-rules",
                "{\"rules\":[{\"percentage\":30,\"anchor\":\"confirmation\",\"offsetDays\":14},"
                        + "{\"percentage\":null,\"anchor\":\"arrival\",\"offsetDays\":-30}]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rules", hasSize(2)));

        JsonNode cost = createOnAccount(token, BOOKING_TP_4, LINE_TP_6, SUPPLIER_TP_3, "1000.00");
        JsonNode confirmed = json(mockMvc.perform(put("/api/booking-costs/" + cost.get("bookingCostId").asText()
                        + "/confirm?acknowledgeCoverage=true").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()));

        assertEquals(false, confirmed.get("defaultScheduleUsed").asBoolean());
        // Aankomst juli 2026 ligt in het verleden: beide termijnen vervallen vandaag en worden samengevoegd.
        assertEquals(1, confirmed.get("installments").size());
        assertEquals(1000.00, confirmed.get("installments").get(0).get("amount").asDouble());
    }

    @Test
    void registerPayment_partialThenFull_marksInstallmentPaid() throws Exception {
        String token = employeeToken();
        String id = createOnAccount(token, BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "1000.00").get("bookingCostId").asText();
        JsonNode confirmed = json(mockMvc.perform(put("/api/booking-costs/" + id + "/confirm")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk()));
        String installmentId = confirmed.get("installments").get(0).get("bookingCostInstallmentId").asText();

        postJson(token, "/api/booking-cost-installments/" + installmentId + "/payments",
                "{\"amount\":400.00,\"paymentDate\":\"2026-11-20\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paidAmount").value(400.00))
                .andExpect(jsonPath("$.openAmount").value(600.00))
                .andExpect(jsonPath("$.installments[0].status").value("partially_paid"))
                .andExpect(jsonPath("$.installments[0].payments[0].paymentMethod").value("transfer"));

        postJson(token, "/api/booking-cost-installments/" + installmentId + "/payments",
                "{\"amount\":700.00,\"paymentDate\":\"2026-11-21\"}")
                .andExpect(status().isBadRequest());

        postJson(token, "/api/booking-cost-installments/" + installmentId + "/payments",
                "{\"amount\":600.00,\"paymentDate\":\"2026-11-21\",\"paymentMethod\":\"transfer\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.openAmount").value(0))
                .andExpect(jsonPath("$.installments[0].status").value("paid"));

        mockMvc.perform(get("/api/bookings/" + BOOKING_PK_1 + "/purchase-summary").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidToSuppliers").value(1000.00))
                .andExpect(jsonPath("$.receivedFromBooker").value(2450.00))
                .andExpect(jsonPath("$.coverageLight").value("green"))
                .andExpect(jsonPath("$.parts[0].type").value("line"))
                .andExpect(jsonPath("$.parts[0].costs[0].check").value("paid"))
                .andExpect(jsonPath("$.parts[0].margin").value(400.00));
    }

    @Test
    void releaseInstallment_setsReleased() throws Exception {
        String token = employeeToken();
        String id = createOnAccount(token, BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "500.00").get("bookingCostId").asText();
        JsonNode confirmed = json(mockMvc.perform(put("/api/booking-costs/" + id + "/confirm")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk()));
        String installmentId = confirmed.get("installments").get(0).get("bookingCostInstallmentId").asText();

        mockMvc.perform(put("/api/booking-cost-installments/" + installmentId + "/release")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments[0].status").value("released"))
                .andExpect(jsonPath("$.installments[0].releasedBy").exists());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Prijswijzigingen en termijnen aanpassen
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void priceChange_afterConfirmation_isLoggedAndAdjustsOpenInstallment() throws Exception {
        String token = employeeToken();
        String id = createOnAccount(token, BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "1000.00").get("bookingCostId").asText();
        mockMvc.perform(put("/api/booking-costs/" + id + "/confirm").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        putJson(token, "/api/booking-costs/" + id, "{\"supplierId\":\"" + SUPPLIER_PK_1
                + "\",\"description\":\"Villa\",\"category\":\"accommodatie\",\"purchasePrice\":1100.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchasePrice").value(1100.00))
                .andExpect(jsonPath("$.installments[0].amount").value(1100.00))
                .andExpect(jsonPath("$.priceChanges", hasSize(1)))
                .andExpect(jsonPath("$.priceChanges[0].oldPrice").value(1000.00))
                .andExpect(jsonPath("$.priceChanges[0].newPrice").value(1100.00))
                .andExpect(jsonPath("$.priceChanges[0].reason").value("manual"))
                .andExpect(jsonPath("$.priceChanges[0].automatic").value(false));
    }

    @Test
    void priceDrop_afterFullPayment_createsCredit() throws Exception {
        String token = employeeToken();
        String id = createOnAccount(token, BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "1000.00").get("bookingCostId").asText();
        JsonNode confirmed = json(mockMvc.perform(put("/api/booking-costs/" + id + "/confirm")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk()));
        String installmentId = confirmed.get("installments").get(0).get("bookingCostInstallmentId").asText();
        postJson(token, "/api/booking-cost-installments/" + installmentId + "/payments",
                "{\"amount\":1000.00,\"paymentDate\":\"2026-11-20\"}").andExpect(status().isCreated());

        putJson(token, "/api/booking-costs/" + id, "{\"supplierId\":\"" + SUPPLIER_PK_1
                + "\",\"description\":\"Villa\",\"category\":\"accommodatie\",\"purchasePrice\":950.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments", hasSize(2)))
                .andExpect(jsonPath("$.installments[1].kind").value("credit"))
                .andExpect(jsonPath("$.installments[1].amount").value(-50.00))
                .andExpect(jsonPath("$.openAmount").value(-50.00));
    }

    @Test
    void updateInstallment_amountMovesToLastInstallment() throws Exception {
        String token = managerToken();
        putJson(token, "/api/suppliers/" + SUPPLIER_TP_3 + "/payment-rules",
                "{\"rules\":[{\"percentage\":30,\"anchor\":\"confirmation\",\"offsetDays\":14},"
                        + "{\"percentage\":null,\"anchor\":\"confirmation\",\"offsetDays\":60}]}")
                .andExpect(status().isOk());
        String id = createOnAccount(token, BOOKING_TP_4, LINE_TP_6, SUPPLIER_TP_3, "1000.00").get("bookingCostId").asText();
        JsonNode confirmed = json(mockMvc.perform(put("/api/booking-costs/" + id + "/confirm?acknowledgeCoverage=true")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk()));
        JsonNode first = confirmed.get("installments").get(0);
        String lastId = confirmed.get("installments").get(1).get("bookingCostInstallmentId").asText();

        putJson(token, "/api/booking-cost-installments/" + first.get("bookingCostInstallmentId").asText(),
                "{\"dueDate\":\"2027-01-15\",\"amount\":500.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments[0].amount").value(500.00))
                .andExpect(jsonPath("$.installments[0].dueDate").value("2027-01-15"))
                .andExpect(jsonPath("$.installments[1].amount").value(500.00));

        putJson(token, "/api/booking-cost-installments/" + lastId, "{\"dueDate\":\"2027-02-01\",\"amount\":400.00}")
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Direct gekocht, geen inkoop, losse leverancier
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void direct_isPaidImmediately_andReceiptCanBeAttached() throws Exception {
        String token = employeeToken();
        String body = "{\"bookingId\":\"" + BOOKING_PK_1 + "\",\"bookingActivityId\":\"" + ACTIVITY_PK_1
                + "\",\"newSupplierName\":\"Webshop museum\",\"description\":\"4 kaartjes\",\"purchaseMethod\":\"direct\","
                + "\"purchasePrice\":60.00,\"directPayment\":{\"paymentMethod\":\"credit_card\",\"paymentDate\":\"2026-11-30\"}}";
        JsonNode cost = json(postJson(token, "/api/booking-costs", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priceStatus").value("confirmed"))
                .andExpect(jsonPath("$.supplierName").value("Webshop museum"))
                .andExpect(jsonPath("$.supplierListed").value(false))
                .andExpect(jsonPath("$.installments", hasSize(1)))
                .andExpect(jsonPath("$.installments[0].status").value("paid"))
                .andExpect(jsonPath("$.paidAmount").value(60.00)));

        mockMvc.perform(get("/api/bookings/" + BOOKING_PK_1 + "/purchase-summary").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.parts[?(@.type=='activity')].costs[0].check").value(hasItem("receipt_missing")));

        String paymentId = cost.get("installments").get(0).get("payments").get(0).get("supplierPaymentId").asText();
        MockMultipartFile file = new MockMultipartFile("file", "bon.pdf", "application/pdf", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/supplier-payments/" + paymentId + "/receipt").file(file)
                        .with(r -> { r.setMethod("PUT"); return r; })
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments[0].payments[0].receiptFileName").value("bon.pdf"));

        mockMvc.perform(get("/api/supplier-payments/" + paymentId + "/receipt").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(new byte[]{1, 2, 3}));

        mockMvc.perform(get("/api/bookings/" + BOOKING_PK_1 + "/purchase-summary").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.parts[?(@.type=='activity')].costs[0].check").value(hasItem("receipt_present")));

        // Een losse leverancier staat niet in de lijst.
        mockMvc.perform(get("/api/suppliers").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[*].name", not(hasItem("Webshop museum"))));
    }

    @Test
    void direct_withoutPayment_returns400() throws Exception {
        String body = "{\"bookingId\":\"" + BOOKING_PK_1 + "\",\"description\":\"Kaartjes\",\"purchaseMethod\":\"direct\","
                + "\"purchasePrice\":60.00}";
        postJson(employeeToken(), "/api/booking-costs", body).andExpect(status().isBadRequest());
    }

    @Test
    void receipt_withWrongType_returns400() throws Exception {
        String token = employeeToken();
        String body = "{\"bookingId\":\"" + BOOKING_PK_1 + "\",\"description\":\"Parkeren\",\"purchaseMethod\":\"direct\","
                + "\"purchasePrice\":12.50,\"directPayment\":{\"paymentMethod\":\"pin\",\"paymentDate\":\"2026-11-30\"}}";
        JsonNode cost = json(postJson(token, "/api/booking-costs", body).andExpect(status().isCreated()));
        String paymentId = cost.get("installments").get(0).get("payments").get(0).get("supplierPaymentId").asText();

        MockMultipartFile file = new MockMultipartFile("file", "x.exe", "application/octet-stream", new byte[]{1});
        mockMvc.perform(multipart("/api/supplier-payments/" + paymentId + "/receipt").file(file)
                        .with(r -> { r.setMethod("PUT"); return r; })
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void none_withPrice_returns400_andFreeIsConfirmed() throws Exception {
        String token = employeeToken();
        postJson(token, "/api/booking-costs", "{\"bookingId\":\"" + BOOKING_PK_1
                + "\",\"description\":\"Wandeling\",\"purchaseMethod\":\"none\",\"purchasePrice\":10.00}")
                .andExpect(status().isBadRequest());

        postJson(token, "/api/booking-costs", "{\"bookingId\":\"" + BOOKING_PK_1
                + "\",\"description\":\"Wandeling\",\"purchaseMethod\":\"none\",\"purchasePrice\":0}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priceStatus").value("confirmed"))
                .andExpect(jsonPath("$.category").value("algemeen"))
                .andExpect(jsonPath("$.installments", hasSize(0)));
    }

    @Test
    void onAccount_withoutSupplier_returns400() throws Exception {
        postJson(employeeToken(), "/api/booking-costs", "{\"bookingId\":\"" + BOOKING_PK_1
                + "\",\"description\":\"Villa\",\"purchaseMethod\":\"on_account\",\"purchasePrice\":100}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void lineOfOtherBooking_returns400() throws Exception {
        postJson(employeeToken(), "/api/booking-costs", "{\"bookingId\":\"" + BOOKING_PK_2 + "\",\"bookingLineId\":\""
                + LINE_PK_1 + "\",\"supplierId\":\"" + SUPPLIER_PK_1
                + "\",\"description\":\"Villa\",\"purchaseMethod\":\"on_account\",\"purchasePrice\":100}")
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Verwijderen
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void delete_withPayment_isBlocked_untilPaymentIsRemoved() throws Exception {
        String token = managerToken();
        String body = "{\"bookingId\":\"" + BOOKING_TP_4 + "\",\"description\":\"Kaartjes\",\"purchaseMethod\":\"direct\","
                + "\"purchasePrice\":30.00,\"directPayment\":{\"paymentMethod\":\"ideal\",\"paymentDate\":\"2026-11-30\"}}";
        JsonNode cost = json(postJson(token, "/api/booking-costs", body).andExpect(status().isCreated()));
        String id = cost.get("bookingCostId").asText();
        String paymentId = cost.get("installments").get(0).get("payments").get(0).get("supplierPaymentId").asText();

        mockMvc.perform(delete("/api/booking-costs/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/supplier-payments/" + paymentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidAmount").value(0));

        mockMvc.perform(delete("/api/booking-costs/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void supplierWithPurchases_cannotBeDeleted() throws Exception {
        String token = managerToken();
        createOnAccount(token, BOOKING_TP_4, LINE_TP_6, SUPPLIER_TP_3, "100.00");

        mockMvc.perform(delete("/api/suppliers/" + SUPPLIER_TP_3).header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Rechten en organisaties
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void employee_cannotDelete_returns403() throws Exception {
        String token = employeeToken();
        String id = createOnAccount(token, BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "100.00").get("bookingCostId").asText();

        mockMvc.perform(delete("/api/booking-costs/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void employee_cannotChangeSupplierPaymentRules_returns403() throws Exception {
        putJson(employeeToken(), "/api/suppliers/" + SUPPLIER_PK_1 + "/payment-rules", "{\"rules\":[]}")
                .andExpect(status().isForbidden());
    }

    @Test
    void admin_withoutPurchaseAuthority_returns403() throws Exception {
        mockMvc.perform(get("/api/booking-costs?bookingId=" + BOOKING_PK_1).header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/bookings/" + BOOKING_PK_1 + "/purchase-summary")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/booking-costs?bookingId=" + BOOKING_PK_1)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/bookings/" + BOOKING_PK_1 + "/purchase-summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void otherOrganization_readIs404_writeIs403() throws Exception {
        String id = createOnAccount(employeeToken(), BOOKING_PK_1, LINE_PK_1, SUPPLIER_PK_1, "100.00")
                .get("bookingCostId").asText();
        String manager = managerToken();

        mockMvc.perform(get("/api/booking-costs?bookingId=" + BOOKING_PK_1).header("Authorization", "Bearer " + manager))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/booking-costs/" + id).header("Authorization", "Bearer " + manager))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bookings/" + BOOKING_PK_1 + "/purchase-summary").header("Authorization", "Bearer " + manager))
                .andExpect(status().isNotFound());
        putJson(manager, "/api/booking-costs/" + id, "{\"description\":\"Hack\",\"category\":\"algemeen\",\"purchasePrice\":1}")
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/booking-costs/" + id + "/confirm").header("Authorization", "Bearer " + manager))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/booking-costs/" + id).header("Authorization", "Bearer " + manager))
                .andExpect(status().isForbidden());
    }

    @Test
    void createForOtherOrganizationsBooking_returns403() throws Exception {
        createOnAccountExpecting(managerToken(), BOOKING_PK_1, SUPPLIER_TP_3).andExpect(status().isForbidden());
        // Een leverancier van een andere organisatie mag ook niet.
        createOnAccountExpecting(managerToken(), BOOKING_TP_4, SUPPLIER_PK_1).andExpect(status().isForbidden());
    }

    private ResultActions createOnAccountExpecting(String token, UUID bookingId, UUID supplierId) throws Exception {
        return postJson(token, "/api/booking-costs", "{\"bookingId\":\"" + bookingId + "\",\"supplierId\":\"" + supplierId
                + "\",\"description\":\"X\",\"purchaseMethod\":\"on_account\",\"purchasePrice\":10}");
    }

    @Test
    void paymentRules_invalidSchedule_returns400() throws Exception {
        putJson(managerToken(), "/api/suppliers/" + SUPPLIER_TP_3 + "/payment-rules",
                "{\"rules\":[{\"percentage\":30,\"anchor\":\"confirmation\",\"offsetDays\":0},"
                        + "{\"percentage\":50,\"anchor\":\"arrival\",\"offsetDays\":0}]}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void paymentRules_otherOrganization_readIs404() throws Exception {
        mockMvc.perform(get("/api/suppliers/" + SUPPLIER_PK_1 + "/payment-rules")
                        .header("Authorization", "Bearer " + managerToken()))
                .andExpect(status().isNotFound());
    }
}
