package nl.puurkroatie.rds.purchase.controller;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import nl.puurkroatie.rds.booking.controller.AbstractBookingControllerTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Inkoopfacturen (fase 2): invoeren door aan te vinken, het zoekveld, de controle tegen de afspraak met de tolerantie,
 * goedkeuren met vier ogen, vrijgeven, deelfacturen en een inkooppost vanuit een factuurregel.
 *
 * Testdata: TechPartner (manager pieter.degroot, medewerker sophie.vandijk), boeking BK-2026-004 van Thomas en Lisa
 * Smit, verblijf 20–27 juli 2026 bij Boutique Hotel Zagreb.
 */
class PurchaseInvoiceControllerTest extends AbstractBookingControllerTest {

    private static final UUID LINE_TP_6 = UUID.fromString("0b000000-0000-0000-0000-000000000006");
    private static final UUID ACCOUNT_SOPHIE = UUID.fromString("e1000000-0000-0000-0000-000000000004");
    private static final UUID ROLE_MANAGER_TP = UUID.fromString("c1000000-0000-0000-0000-000000000003");

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    // ---------------------------------------------------------------------------------------------------------------
    // Hulpjes
    // ---------------------------------------------------------------------------------------------------------------

    private ResultActions send(String token, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                               String json) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json == null ? "" : json));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    /** Een bevestigde inkooppost op rekening bij Boutique Hotel Zagreb voor BK-2026-004. */
    private String confirmedCost(String token, String price) throws Exception {
        String body = "{\"bookingId\":\"" + BOOKING_TP_4 + "\",\"bookingLineId\":\"" + LINE_TP_6 + "\",\"supplierId\":\""
                + SUPPLIER_TP_3 + "\",\"description\":\"Hotel\",\"purchaseMethod\":\"on_account\",\"purchasePrice\":"
                + price + ",\"supplierReference\":\"BHZ-77\"}";
        String id = json(send(token, post("/api/booking-costs"), body).andExpect(status().isCreated()))
                .get("bookingCostId").asText();
        send(token, put("/api/booking-costs/" + id + "/confirm?acknowledgeCoverage=true"), null).andExpect(status().isOk());
        return id;
    }

    private String invoiceBody(String number, String total, String lines) {
        return "{\"supplierId\":\"" + SUPPLIER_TP_3 + "\",\"invoiceNumber\":\"" + number + "\",\"invoiceDate\":\"2026-07-01\","
                + "\"totalAmount\":" + total + ",\"lines\":[" + lines + "]}";
    }

    private String line(String costId, String amount, boolean partial) {
        return "{\"bookingCostId\":\"" + costId + "\",\"amount\":" + amount + ",\"partial\":" + partial + "}";
    }

    private JsonNode createInvoice(String token, String number, String total, String lines) throws Exception {
        return json(send(token, post("/api/purchase-invoices"), invoiceBody(number, total, lines))
                .andExpect(status().isCreated()));
    }

    private JsonNode cost(String token, String costId) throws Exception {
        return json(send(token, get("/api/booking-costs/" + costId), null).andExpect(status().isOk()));
    }

    /** Maakt sophie.vandijk ook manager: dan zijn er twee goedkeurders en gelden vier ogen. */
    private void makeSophieManager() {
        entityManager.flush();
        jdbcTemplate.update("INSERT INTO account_role (account_id, role_id, created_at, tenant_organization) "
                + "VALUES (?, ?, now(), ?)", ACCOUNT_SOPHIE, ROLE_MANAGER_TP, ORG_TECHPARTNER_ID);
        entityManager.clear();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Invoeren, controleren, goedkeuren
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void invoiceWithinTolerance_isApprovedAndAdjustsPriceAutomatically() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "1000.00");

        JsonNode invoice = createInvoice(token, "F-1", "1003.00", line(costId, "1003.00", false));
        assertEquals("received", invoice.get("status").asText());
        assertTrue(invoice.get("canSubmit").asBoolean());
        assertEquals(3.00, invoice.get("checks").get(0).get("difference").asDouble());
        assertEquals(5.00, invoice.get("checks").get(0).get("toleranceLimit").asDouble());
        assertFalse(invoice.get("checks").get(0).get("aboveTolerance").asBoolean());
        assertFalse(invoice.get("secondPersonNeeded").asBoolean());

        String id = invoice.get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + id + "/ready"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ready"));
        send(token, put("/api/purchase-invoices/" + id + "/approve"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("approved"));

        JsonNode cost = cost(token, costId);
        assertEquals(1003.00, cost.get("purchasePrice").asDouble());
        JsonNode change = cost.get("priceChanges").get(0);
        assertEquals("invoice", change.get("reason").asText());
        assertTrue(change.get("automatic").asBoolean());
        assertEquals(id, change.get("purchaseInvoiceId").asText());
        JsonNode installment = cost.get("installments").get(0);
        assertEquals("released", installment.get("status").asText());
        assertEquals(1003.00, installment.get("amount").asDouble());
        assertEquals("2026-07-31", installment.get("dueDate").asText(), "Vaste regel: 30 dagen na factuurdatum");
        assertFalse(installment.get("awaitingInvoice").asBoolean());
    }

    @Test
    void invoiceAboveTolerance_isAHumanDecision_loggedByName() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "1000.00");
        JsonNode invoice = createInvoice(token, "F-2", "1050.00", line(costId, "1050.00", false));
        assertTrue(invoice.get("checks").get(0).get("aboveTolerance").asBoolean());

        String id = invoice.get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + id + "/ready"), null).andExpect(status().isOk());
        // Eén goedkeurder in de organisatie: die beslist zelf.
        send(token, put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isOk());

        JsonNode change = cost(token, costId).get("priceChanges").get(0);
        assertEquals(1050.00, change.get("newPrice").asDouble());
        assertFalse(change.get("automatic").asBoolean());
    }

    @Test
    void fourEyes_deviationNeedsAnotherApprover() throws Exception {
        makeSophieManager();
        String pieter = managerToken();
        String costId = confirmedCost(pieter, "1000.00");
        JsonNode invoice = createInvoice(pieter, "F-3", "1100.00", line(costId, "1100.00", false));
        assertTrue(invoice.get("secondPersonNeeded").asBoolean());
        String id = invoice.get("purchaseInvoiceId").asText();
        send(pieter, put("/api/purchase-invoices/" + id + "/ready"), null).andExpect(status().isOk());

        send(pieter, put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isConflict());
        send(loginAndGetToken("sophie.vandijk", DEFAULT_PASSWORD), put("/api/purchase-invoices/" + id + "/approve"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedBy").value(ACCOUNT_SOPHIE.toString()));
    }

    @Test
    void fourEyes_invoiceWithoutDeviation_mayBeApprovedByTheSamePerson() throws Exception {
        makeSophieManager();
        String pieter = managerToken();
        String costId = confirmedCost(pieter, "1000.00");
        String id = createInvoice(pieter, "F-4", "1000.00", line(costId, "1000.00", false)).get("purchaseInvoiceId").asText();
        send(pieter, put("/api/purchase-invoices/" + id + "/ready"), null).andExpect(status().isOk());
        send(pieter, put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isOk());
    }

    @Test
    void partialInvoice_releasesDepositOnly_finalInvoiceReleasesTheRest() throws Exception {
        String token = managerToken();
        send(token, put("/api/suppliers/" + SUPPLIER_TP_3 + "/payment-rules"),
                "{\"rules\":[{\"percentage\":30,\"anchor\":\"confirmation\",\"offsetDays\":0},"
                        + "{\"percentage\":null,\"anchor\":\"confirmation\",\"offsetDays\":30}]}")
                .andExpect(status().isOk());
        String costId = confirmedCost(token, "1000.00");

        String deposit = createInvoice(token, "V-1", "300.00", line(costId, "300.00", true)).get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + deposit + "/ready"), null).andExpect(status().isOk());
        send(token, put("/api/purchase-invoices/" + deposit + "/approve"), null).andExpect(status().isOk());
        JsonNode afterDeposit = cost(token, costId);
        assertEquals("released", afterDeposit.get("installments").get(0).get("status").asText());
        assertEquals("open", afterDeposit.get("installments").get(1).get("status").asText());
        assertEquals(1000.00, afterDeposit.get("purchasePrice").asDouble(), "Een deelfactuur verandert de prijs niet");

        JsonNode finalInvoice = createInvoice(token, "E-1", "700.00", line(costId, "700.00", false));
        assertEquals(300.00, finalInvoice.get("checks").get(0).get("invoicedBefore").asDouble());
        assertEquals(0.00, finalInvoice.get("checks").get(0).get("difference").asDouble());
        String finalId = finalInvoice.get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + finalId + "/ready"), null).andExpect(status().isOk());
        send(token, put("/api/purchase-invoices/" + finalId + "/approve"), null).andExpect(status().isOk());
        JsonNode done = cost(token, costId);
        assertEquals("released", done.get("installments").get(1).get("status").asText());
        assertEquals(0, done.get("priceChanges").size());
    }

    @Test
    void lineWithoutAgreement_createsCostFromInvoice_confirmedOnApproval() throws Exception {
        String token = managerToken();
        JsonNode invoice = createInvoice(token, "F-5", "15.00",
                "{\"newCost\":{\"category\":\"algemeen\",\"description\":\"Administratiekosten\"},\"amount\":15.00}");
        JsonNode check = invoice.get("checks").get(0);
        assertTrue(check.get("createdFromInvoice").asBoolean());
        assertEquals("new_cost", invoice.get("lines").get(0).get("matchedBy").asText());
        String costId = check.get("bookingCostId").asText();
        JsonNode created = cost(token, costId);
        assertTrue(created.get("createdFromInvoice").asBoolean());
        assertEquals("estimated", created.get("priceStatus").asText());

        String id = invoice.get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + id + "/ready"), null).andExpect(status().isOk());
        send(token, put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isOk());
        JsonNode approved = cost(token, costId);
        assertEquals("confirmed", approved.get("priceStatus").asText());
        assertEquals("released", approved.get("installments").get(0).get("status").asText());
    }

    @Test
    void deletingAnInvoice_removesTheCostItCreated() throws Exception {
        String token = managerToken();
        JsonNode invoice = createInvoice(token, "F-6", "20.00",
                "{\"newCost\":{\"category\":\"algemeen\",\"description\":\"Extra bed\"},\"amount\":20.00}");
        String costId = invoice.get("checks").get(0).get("bookingCostId").asText();

        send(token, delete("/api/purchase-invoices/" + invoice.get("purchaseInvoiceId").asText()), null)
                .andExpect(status().isNoContent());
        send(token, get("/api/booking-costs/" + costId), null).andExpect(status().isNotFound());
    }

    @Test
    void submit_whenLinesDoNotAddUp_isRejected() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "1000.00");
        JsonNode invoice = createInvoice(token, "F-7", "1020.00", line(costId, "1000.00", false));
        assertFalse(invoice.get("canSubmit").asBoolean());
        assertEquals(20.00, invoice.get("difference").asDouble());
        send(token, put("/api/purchase-invoices/" + invoice.get("purchaseInvoiceId").asText() + "/ready"), null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void sameInvoiceNumberTwice_isAConflict() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "100.00");
        createInvoice(token, "DUP-1", "100.00", line(costId, "100.00", false));
        send(token, post("/api/purchase-invoices"), invoiceBody("dup-1", "100.00", line(costId, "100.00", false)))
                .andExpect(status().isConflict());
    }

    @Test
    void reject_thenEdit_goesBackToReceived() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "100.00");
        String id = createInvoice(token, "F-8", "100.00", line(costId, "100.00", false)).get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + id + "/reject"), "{\"reason\":\"Verkeerde boeking\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.rejectionReason").value("Verkeerde boeking"));
        send(token, put("/api/purchase-invoices/" + id), invoiceBody("F-8", "100.00", line(costId, "100.00", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("received"))
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());
    }

    @Test
    void approvedInvoice_cannotChange() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "100.00");
        String id = createInvoice(token, "F-9", "100.00", line(costId, "100.00", false)).get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + id + "/ready"), null).andExpect(status().isOk());
        send(token, put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isOk());
        send(token, put("/api/purchase-invoices/" + id), invoiceBody("F-9", "100.00", line(costId, "100.00", false)))
                .andExpect(status().isConflict());
        send(token, delete("/api/purchase-invoices/" + id), null).andExpect(status().isConflict());
        send(token, delete("/api/booking-costs/" + costId), null).andExpect(status().isConflict());
    }

    @Test
    void file_canBeAttachedAndDownloaded() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "100.00");
        String id = createInvoice(token, "F-10", "100.00", line(costId, "100.00", false)).get("purchaseInvoiceId").asText();
        MockMultipartFile pdf = new MockMultipartFile("file", "factuur.pdf", "application/pdf", "%PDF-1.4".getBytes());
        mockMvc.perform(multipart("/api/purchase-invoices/" + id + "/file").file(pdf)
                        .with(r -> { r.setMethod("PUT"); return r; })
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("factuur.pdf"));
        send(token, get("/api/purchase-invoices/" + id + "/file"), null).andExpect(status().isOk());
        send(token, get("/api/purchase-invoices"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fileName").value("factuur.pdf"));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Open posten en zoeken
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void openCosts_findByNameDespiteSpelling_andDisappearAfterFinalInvoice() throws Exception {
        String token = managerToken();
        String costId = confirmedCost(token, "1000.00");
        String url = "/api/booking-costs/open?supplierId=" + SUPPLIER_TP_3;

        send(token, get(url + "&q=smyt"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingCostId == '" + costId + "')]", hasSize(1)))
                .andExpect(jsonPath("$[0].names", hasSize(2)));
        send(token, get(url + "&q=22-07"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingCostId == '" + costId + "')]", hasSize(1)));
        send(token, get(url + "&q=1001"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingCostId == '" + costId + "')]", hasSize(1)));
        send(token, get(url + "&q=jansen"), null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        send(token, get(url + "&from=2026-07-01&until=2026-07-31"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingCostId == '" + costId + "')]", hasSize(1)));
        send(token, get(url + "&from=2026-09-01&until=2026-09-30"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingCostId == '" + costId + "')]", hasSize(0)));

        createInvoice(token, "F-11", "1000.00", line(costId, "1000.00", false));
        send(token, get(url + "&q=smit"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingCostId == '" + costId + "')]", hasSize(0)));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Rechten en organisaties
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void employee_enterButNotApprove() throws Exception {
        String sophie = loginAndGetToken("sophie.vandijk", DEFAULT_PASSWORD);
        String costId = confirmedCost(managerToken(), "100.00");
        String id = createInvoice(sophie, "F-12", "100.00", line(costId, "100.00", false)).get("purchaseInvoiceId").asText();
        send(sophie, put("/api/purchase-invoices/" + id + "/ready"), null).andExpect(status().isOk());
        send(sophie, put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isForbidden());
        send(managerToken(), put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isOk());
    }

    @Test
    void otherOrganization_cannotSeeOrUseInvoices() throws Exception {
        String costId = confirmedCost(managerToken(), "100.00");
        String id = createInvoice(managerToken(), "F-13", "100.00", line(costId, "100.00", false))
                .get("purchaseInvoiceId").asText();
        String wendy = loginAndGetToken("wendy.vos", DEFAULT_PASSWORD);
        send(wendy, get("/api/purchase-invoices/" + id), null).andExpect(status().isNotFound());
        send(wendy, put("/api/purchase-invoices/" + id + "/approve"), null).andExpect(status().isForbidden());
        send(wendy, post("/api/purchase-invoices"), invoiceBody("X", "100.00", line(costId, "100.00", false)))
                .andExpect(status().isForbidden());
        send(wendy, get("/api/purchase-invoices"), null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }
}
