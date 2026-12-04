package nl.puurkroatie.rds.purchase.controller;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import nl.puurkroatie.rds.booking.controller.AbstractBookingControllerTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Betaalrun (fase 2): betaalrekeningen, IBAN-beheer met goedkeuring en wachttijd, verzamelen per leverancier, vier ogen,
 * het betaalbestand pain.001 en handmatig op betaald zetten. Testdata: TechPartner (manager pieter.degroot, medewerker
 * sophie.vandijk), BK-2026-004 bij Boutique Hotel Zagreb (adres in Zagreb, "Kroatie").
 */
class PaymentBatchControllerTest extends AbstractBookingControllerTest {

    private static final UUID LINE_TP_6 = UUID.fromString("0b000000-0000-0000-0000-000000000006");
    private static final UUID ACCOUNT_SOPHIE = UUID.fromString("e1000000-0000-0000-0000-000000000004");
    private static final UUID ROLE_MANAGER_TP = UUID.fromString("c1000000-0000-0000-0000-000000000003");
    private static final String ORG_IBAN = "NL91ABNA0417164300";
    private static final String SUPPLIER_IBAN = "HR1210010051863000160";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;

    // ---------------------------------------------------------------------------------------------------------------
    // Hulpjes
    // ---------------------------------------------------------------------------------------------------------------

    private ResultActions send(String token, MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json == null ? "" : json));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private void bankAccount(String token) throws Exception {
        send(token, post("/api/organization-bank-accounts"),
                "{\"iban\":\"NL91 ABNA 0417 1643 00\",\"accountHolder\":\"TechPartner BV\",\"isDefault\":false}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iban").value(ORG_IBAN))
                .andExpect(jsonPath("$.isDefault").value(true));
    }

    /** IBAN vastleggen bij de leverancier en de wachttijd van 24 uur laten verlopen. */
    private void supplierIban(String token) throws Exception {
        send(token, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"" + SUPPLIER_IBAN + "\",\"accountHolderName\":\"Boutique Hotel Zagreb d.o.o.\",\"phoneVerified\":true}")
                .andExpect(status().isOk());
        entityManager.flush();
        jdbcTemplate.update("UPDATE supplier SET bank_effective_from = now() - interval '1 day' WHERE supplier_id = ?",
                SUPPLIER_TP_3);
        entityManager.clear();
    }

    /** Een bevestigde inkooppost met een goedgekeurde factuur: het termijn is vrijgegeven, vervalt 31-07-2026. */
    private String releasedCost(String token, String price) throws Exception {
        String body = "{\"bookingId\":\"" + BOOKING_TP_4 + "\",\"bookingLineId\":\"" + LINE_TP_6 + "\",\"supplierId\":\""
                + SUPPLIER_TP_3 + "\",\"description\":\"Hotel\",\"purchaseMethod\":\"on_account\",\"purchasePrice\":"
                + price + ",\"supplierReference\":\"BHZ-77\"}";
        String costId = json(send(token, post("/api/booking-costs"), body).andExpect(status().isCreated()))
                .get("bookingCostId").asText();
        send(token, put("/api/booking-costs/" + costId + "/confirm?acknowledgeCoverage=true"), null).andExpect(status().isOk());
        String invoice = "{\"supplierId\":\"" + SUPPLIER_TP_3 + "\",\"invoiceNumber\":\"F-" + UUID.randomUUID()
                + "\",\"invoiceDate\":\"2026-07-01\",\"totalAmount\":" + price + ",\"lines\":[{\"bookingCostId\":\""
                + costId + "\",\"amount\":" + price + "}]}";
        String invoiceId = json(send(token, post("/api/purchase-invoices"), invoice).andExpect(status().isCreated()))
                .get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + invoiceId + "/ready"), null).andExpect(status().isOk());
        send(token, put("/api/purchase-invoices/" + invoiceId + "/approve"), null).andExpect(status().isOk());
        return costId;
    }

    private JsonNode createBatch(String token) throws Exception {
        return json(send(token, post("/api/payment-batches"), "{\"payUntilDate\":\"2026-07-31\"}")
                .andExpect(status().isCreated()));
    }

    private void makeSophieManager() {
        entityManager.flush();
        jdbcTemplate.update("INSERT INTO account_role (account_id, role_id, created_at, tenant_organization) "
                + "VALUES (?, ?, now(), ?)", ACCOUNT_SOPHIE, ROLE_MANAGER_TP, ORG_TECHPARTNER_ID);
        entityManager.clear();
    }

    private String sophieToken() throws Exception {
        return loginAndGetToken("sophie.vandijk", DEFAULT_PASSWORD);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // De hele weg: verzamelen, goedkeuren, bestand, betaald
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void paymentRun_fromReleasedInstallmentToPaid() throws Exception {
        String token = managerToken();
        bankAccount(token);
        supplierIban(token);
        String costId = releasedCost(token, "1000.00");

        JsonNode batch = createBatch(token);
        assertEquals("draft", batch.get("status").asText());
        assertEquals(1000.00, batch.get("totalAmount").asDouble());
        JsonNode payment = batch.get("payments").get(0);
        assertEquals(SUPPLIER_IBAN, payment.get("iban").asText());
        assertEquals(35, payment.get("endToEndId").asText().length());
        assertTrue(payment.get("ibanRecentlyChanged").asBoolean());
        assertTrue(payment.get("remittanceInfo").asText().contains("BHZ-77"));
        assertTrue(payment.get("items").get(0).get("coverageRed").asBoolean(), "De boeker heeft nog niets betaald");

        send(token, get("/api/booking-costs/" + costId), null)
                .andExpect(jsonPath("$.installments[0].status").value("in_payment_run"));
        String installmentId = payment.get("items").get(0).get("bookingCostInstallmentId").asText();
        send(token, post("/api/booking-cost-installments/" + installmentId + "/payments"),
                "{\"amount\":1000.00,\"paymentDate\":\"2026-07-20\"}").andExpect(status().isConflict());

        String id = batch.get("paymentBatchId").asText();
        send(token, get("/api/payment-batches/" + id + "/pain001"), null).andExpect(status().isConflict());
        send(token, put("/api/payment-batches/" + id + "/approve"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("approved"));

        String xml = send(token, get("/api/payment-batches/" + id + "/pain001"), null)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=\"betaalrun-")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(xml.contains("urn:iso:std:iso:20022:tech:xsd:pain.001.001.09"));
        assertTrue(xml.contains("<BtchBookg>false</BtchBookg>"));
        assertTrue(xml.contains("<IBAN>" + SUPPLIER_IBAN + "</IBAN>"));
        assertTrue(xml.contains("<IBAN>" + ORG_IBAN + "</IBAN>"));
        assertTrue(xml.contains("<Ctry>HR</Ctry>"), "Adres gestructureerd bekend: gaat mee");
        assertTrue(xml.contains("<InstdAmt Ccy=\"EUR\">1000.00</InstdAmt>"));

        JsonNode sent = json(send(token, get("/api/payment-batches/" + id), null));
        assertEquals("file_created", sent.get("status").asText());
        assertEquals("sent", sent.get("payments").get(0).get("status").asText());

        send(token, put("/api/payment-batches/" + id + "/paid"), "{\"paymentDate\":\"2026-08-01\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("completed"))
                .andExpect(jsonPath("$.payments[0].status").value("paid"));
        send(token, get("/api/booking-costs/" + costId), null)
                .andExpect(jsonPath("$.installments[0].status").value("paid"))
                .andExpect(jsonPath("$.paidAmount").value(1000.00));
        send(token, get("/api/payment-batches"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].paymentCount").value(1));
    }

    @Test
    void create_withoutBankAccount_orWithoutAnythingDue_isAConflict() throws Exception {
        String token = managerToken();
        send(token, post("/api/payment-batches"), "{\"payUntilDate\":\"2026-07-31\"}").andExpect(status().isConflict());
        bankAccount(token);
        send(token, post("/api/payment-batches"), "{\"payUntilDate\":\"2026-07-31\"}").andExpect(status().isConflict());
    }

    @Test
    void supplierWithoutIbanOrStillWaiting_isSkipped() throws Exception {
        String token = managerToken();
        bankAccount(token);
        releasedCost(token, "500.00");
        send(token, post("/api/payment-batches"), "{\"payUntilDate\":\"2026-07-31\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Boutique Hotel Zagreb (geen IBAN bekend)")));

        send(token, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"" + SUPPLIER_IBAN + "\",\"accountHolderName\":\"Boutique Hotel Zagreb d.o.o.\",\"phoneVerified\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.waiting").value(true));
        // Eén goedkeurder: het IBAN geldt pas na 24 uur.
        send(token, post("/api/payment-batches"), "{\"payUntilDate\":\"2026-07-31\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("IBAN net gewijzigd, wacht nog")));
    }

    @Test
    void draft_removeTheOnlyItem_leavesNothingToApprove() throws Exception {
        String token = managerToken();
        bankAccount(token);
        supplierIban(token);
        releasedCost(token, "400.00");
        JsonNode batch = createBatch(token);
        String id = batch.get("paymentBatchId").asText();
        JsonNode payment = batch.get("payments").get(0);
        send(token, delete("/api/payment-batches/" + id + "/payments/" + payment.get("supplierPaymentId").asText()
                + "/installments/" + payment.get("items").get(0).get("bookingCostInstallmentId").asText()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments", hasSize(0)));
        send(token, put("/api/payment-batches/" + id + "/approve"), null).andExpect(status().isConflict());
    }

    @Test
    void cancel_putsInstallmentsBackForTheNextRun() throws Exception {
        String token = managerToken();
        bankAccount(token);
        supplierIban(token);
        String costId = releasedCost(token, "300.00");
        String id = createBatch(token).get("paymentBatchId").asText();
        send(token, put("/api/payment-batches/" + id + "/cancel"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelled"))
                .andExpect(jsonPath("$.payments[0].status").value("failed"));
        send(token, get("/api/booking-costs/" + costId), null)
                .andExpect(jsonPath("$.installments[0].status").value("released"));
        createBatch(token);
    }

    @Test
    void failedTransfer_releasesTheInstallmentAgain() throws Exception {
        String token = managerToken();
        bankAccount(token);
        supplierIban(token);
        String costId = releasedCost(token, "250.00");
        JsonNode batch = createBatch(token);
        String id = batch.get("paymentBatchId").asText();
        send(token, put("/api/payment-batches/" + id + "/approve"), null).andExpect(status().isOk());
        send(token, get("/api/payment-batches/" + id + "/pain001"), null).andExpect(status().isOk());
        send(token, put("/api/payment-batches/" + id + "/payments/" + batch.get("payments").get(0).get("supplierPaymentId").asText()
                + "/failed"), "{\"note\":\"IBAN onbekend\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("completed"));
        send(token, get("/api/booking-costs/" + costId), null)
                .andExpect(jsonPath("$.installments[0].status").value("released"));
    }

    @Test
    void fourEyes_paymentRunIsApprovedByAnother() throws Exception {
        String pieter = managerToken();
        bankAccount(pieter);
        supplierIban(pieter);
        releasedCost(pieter, "800.00");
        makeSophieManager();
        JsonNode batch = createBatch(pieter);
        assertTrue(batch.get("secondPersonNeeded").asBoolean());
        String id = batch.get("paymentBatchId").asText();
        send(pieter, put("/api/payment-batches/" + id + "/approve"), null).andExpect(status().isConflict());
        send(sophieToken(), put("/api/payment-batches/" + id + "/approve"), null).andExpect(status().isOk());
    }

    @Test
    void payViaRdsOff_hidesThePaymentRun() throws Exception {
        String token = managerToken();
        JsonNode settings = json(send(token, get("/api/organization-settings/mine"), null).andExpect(status().isOk()));
        assertTrue(settings.get("payViaRds").asBoolean(), "Standaard aan");
        ((com.fasterxml.jackson.databind.node.ObjectNode) settings).put("payViaRds", false);
        send(token, put("/api/organization-settings/mine"), settings.toString())
                .andExpect(status().isOk()).andExpect(jsonPath("$.payViaRds").value(false));
        bankAccount(token);
        send(token, post("/api/payment-batches"), "{\"payUntilDate\":\"2026-07-31\"}").andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // IBAN-beheer
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void ibanChange_singleApprover_waits24HoursAndIsLogged() throws Exception {
        String token = managerToken();
        JsonNode bank = json(send(token, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"hr12 1001 0051 8630 0016 0\",\"bic\":\"zabahr2x\",\"accountHolderName\":\"Boutique Hotel Zagreb d.o.o.\",\"phoneVerified\":true}")
                .andExpect(status().isOk()));
        assertEquals(SUPPLIER_IBAN, bank.get("iban").asText());
        assertEquals("ZABAHR2X", bank.get("bic").asText());
        assertTrue(bank.get("waiting").asBoolean());
        assertFalse(bank.get("secondPersonNeeded").asBoolean());
        JsonNode logged = bank.get("history").get(0);
        assertEquals("approved", logged.get("status").asText());
        assertNotNull(logged.get("phoneVerifiedBy").asText());
        assertTrue(bank.get("pendingChange").isNull());
    }

    @Test
    void ibanChange_fourEyes_pendingUntilAnotherApproves() throws Exception {
        makeSophieManager();
        String pieter = managerToken();
        JsonNode bank = json(send(pieter, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"" + SUPPLIER_IBAN + "\",\"accountHolderName\":\"Boutique Hotel Zagreb d.o.o.\",\"phoneVerified\":true}")
                .andExpect(status().isOk()));
        assertTrue(bank.get("iban").isNull(), "Nog niet goedgekeurd: geen IBAN");
        String changeId = bank.get("pendingChange").get("supplierBankChangeId").asText();

        send(pieter, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"" + SUPPLIER_IBAN + "\",\"accountHolderName\":\"X\",\"phoneVerified\":true}")
                .andExpect(status().isConflict());
        send(pieter, put("/api/supplier-bank-changes/" + changeId + "/approve"), null).andExpect(status().isConflict());
        String sophie = sophieToken();
        send(sophie, get("/api/supplier-bank-changes"), null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        send(sophie, put("/api/supplier-bank-changes/" + changeId + "/approve"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.iban").value(SUPPLIER_IBAN))
                .andExpect(jsonPath("$.waiting").value(false));
    }

    @Test
    void ibanChange_validation() throws Exception {
        String token = managerToken();
        send(token, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"NL00ABNA0417164300\",\"accountHolderName\":\"X\",\"phoneVerified\":true}")
                .andExpect(status().isBadRequest());
        send(token, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"" + SUPPLIER_IBAN + "\",\"accountHolderName\":\"X\",\"phoneVerified\":false}")
                .andExpect(status().isBadRequest());
        send(sophieToken(), put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"" + SUPPLIER_IBAN + "\",\"accountHolderName\":\"X\",\"phoneVerified\":true}")
                .andExpect(status().isForbidden());
        send(loginAndGetToken("wendy.vos", DEFAULT_PASSWORD), get("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"), null)
                .andExpect(status().isNotFound());
    }

    @Test
    void supplierForm_keepsBankDetails_andSetsNonEuro() throws Exception {
        String token = managerToken();
        supplierIban(token);
        send(token, put("/api/suppliers/" + SUPPLIER_TP_3),
                "{\"key\":\"SUP-BH-001\",\"name\":\"Boutique Hotel Zagreb\",\"nonEuro\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonEuro").value(true));
        send(token, get("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"), null)
                .andExpect(jsonPath("$.iban").value(SUPPLIER_IBAN))
                .andExpect(jsonPath("$.nonEuro").value(true));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Betaalrekeningen
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void bankAccounts_oneDefault_andInUseCannotBeDeleted() throws Exception {
        String token = managerToken();
        bankAccount(token);
        JsonNode second = json(send(token, post("/api/organization-bank-accounts"),
                "{\"iban\":\"DE89370400440532013000\",\"bic\":\"COBADEFFXXX\",\"accountHolder\":\"TechPartner BV\",\"isDefault\":true}")
                .andExpect(status().isCreated()));
        send(token, get("/api/organization-bank-accounts"), null)
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].iban").value("DE89370400440532013000"))
                .andExpect(jsonPath("$[1].isDefault").value(false));
        send(token, post("/api/organization-bank-accounts"),
                "{\"iban\":\"" + ORG_IBAN + "\",\"accountHolder\":\"Dubbel\",\"isDefault\":false}")
                .andExpect(status().isConflict());

        supplierIban(token);
        releasedCost(token, "100.00");
        createBatch(token);
        send(token, delete("/api/organization-bank-accounts/" + second.get("organizationBankAccountId").asText()), null)
                .andExpect(status().isConflict());
        send(sophieToken(), post("/api/organization-bank-accounts"),
                "{\"iban\":\"" + ORG_IBAN + "\",\"accountHolder\":\"X\"}").andExpect(status().isForbidden());
    }
}
