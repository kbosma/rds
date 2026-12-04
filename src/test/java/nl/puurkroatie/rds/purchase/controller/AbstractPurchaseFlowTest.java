package nl.puurkroatie.rds.purchase.controller;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import nl.puurkroatie.rds.booking.controller.AbstractBookingControllerTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Gedeelde opzet voor de tests van facturen, betaalrun, afschrift en export: betaalrekening, IBAN van de leverancier,
 * een vrijgegeven termijn en een betaalrun. Testdata: TechPartner (manager pieter.degroot, medewerker sophie.vandijk),
 * BK-2026-004 bij Boutique Hotel Zagreb (vertrek 20-07-2026, verkoop € 1.650; adres in Zagreb, "Kroatie").
 */
abstract class AbstractPurchaseFlowTest extends AbstractBookingControllerTest {

    protected static final UUID LINE_TP_6 = UUID.fromString("0b000000-0000-0000-0000-000000000006");
    protected static final UUID ACCOUNT_SOPHIE = UUID.fromString("e1000000-0000-0000-0000-000000000004");
    protected static final UUID ROLE_MANAGER_TP = UUID.fromString("c1000000-0000-0000-0000-000000000003");
    protected static final String ORG_IBAN = "NL91ABNA0417164300";
    protected static final String SUPPLIER_IBAN = "HR1210010051863000160";

    @Autowired
    protected JdbcTemplate jdbcTemplate;
    @Autowired
    protected EntityManager entityManager;

    // ---------------------------------------------------------------------------------------------------------------
    // Hulpjes
    // ---------------------------------------------------------------------------------------------------------------

    protected ResultActions send(String token, MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json == null ? "" : json));
    }

    protected JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    protected void bankAccount(String token) throws Exception {
        send(token, post("/api/organization-bank-accounts"),
                "{\"iban\":\"NL91 ABNA 0417 1643 00\",\"accountHolder\":\"TechPartner BV\",\"isDefault\":false}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iban").value(ORG_IBAN))
                .andExpect(jsonPath("$.isDefault").value(true));
    }

    /** IBAN vastleggen bij de leverancier en de wachttijd van 24 uur laten verlopen. */
    protected void supplierIban(String token) throws Exception {
        send(token, put("/api/suppliers/" + SUPPLIER_TP_3 + "/bank"),
                "{\"iban\":\"" + SUPPLIER_IBAN + "\",\"accountHolderName\":\"Boutique Hotel Zagreb d.o.o.\",\"phoneVerified\":true}")
                .andExpect(status().isOk());
        entityManager.flush();
        jdbcTemplate.update("UPDATE supplier SET bank_effective_from = now() - interval '1 day' WHERE supplier_id = ?",
                SUPPLIER_TP_3);
        entityManager.clear();
    }

    /** Een bevestigde inkooppost met een goedgekeurde factuur: het termijn is vrijgegeven, vervalt 31-07-2026. */
    protected String releasedCost(String token, String price) throws Exception {
        return releasedCost(token, price, "F-" + UUID.randomUUID());
    }

    /** Als {@link #releasedCost(String, String)}, met een eigen factuurnummer. */
    protected String releasedCost(String token, String price, String invoiceNumber) throws Exception {
        String body = "{\"bookingId\":\"" + BOOKING_TP_4 + "\",\"bookingLineId\":\"" + LINE_TP_6 + "\",\"supplierId\":\""
                + SUPPLIER_TP_3 + "\",\"description\":\"Hotel\",\"purchaseMethod\":\"on_account\",\"purchasePrice\":"
                + price + ",\"supplierReference\":\"BHZ-77\"}";
        String costId = json(send(token, post("/api/booking-costs"), body).andExpect(status().isCreated()))
                .get("bookingCostId").asText();
        send(token, put("/api/booking-costs/" + costId + "/confirm?acknowledgeCoverage=true"), null).andExpect(status().isOk());
        String invoice = "{\"supplierId\":\"" + SUPPLIER_TP_3 + "\",\"invoiceNumber\":\"" + invoiceNumber
                + "\",\"invoiceDate\":\"2026-07-01\",\"totalAmount\":" + price + ",\"lines\":[{\"bookingCostId\":\""
                + costId + "\",\"amount\":" + price + "}]}";
        String invoiceId = json(send(token, post("/api/purchase-invoices"), invoice).andExpect(status().isCreated()))
                .get("purchaseInvoiceId").asText();
        send(token, put("/api/purchase-invoices/" + invoiceId + "/ready"), null).andExpect(status().isOk());
        send(token, put("/api/purchase-invoices/" + invoiceId + "/approve"), null).andExpect(status().isOk());
        return costId;
    }

    protected JsonNode createBatch(String token) throws Exception {
        return json(send(token, post("/api/payment-batches"), "{\"payUntilDate\":\"2026-07-31\"}")
                .andExpect(status().isCreated()));
    }

    protected void makeSophieManager() {
        entityManager.flush();
        jdbcTemplate.update("INSERT INTO account_role (account_id, role_id, created_at, tenant_organization) "
                + "VALUES (?, ?, now(), ?)", ACCOUNT_SOPHIE, ROLE_MANAGER_TP, ORG_TECHPARTNER_ID);
        entityManager.clear();
    }

    protected String sophieToken() throws Exception {
        return loginAndGetToken("sophie.vandijk", DEFAULT_PASSWORD);
    }

}
