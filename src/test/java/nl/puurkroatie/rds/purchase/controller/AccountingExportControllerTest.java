package nl.puurkroatie.rds.purchase.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Rapportage inkoop (§12.2, §12.3) en de export naar de boekhouding (§13.4): CSV en pdf's in één zip, alleen wat nog
 * niet eerder is geëxporteerd, en wat daarna is gewijzigd als correctie. BK-2026-004 vertrekt op 20-07-2026 en is verkocht voor € 1.685 (verblijf € 1.650, activiteit € 35).
 */
class AccountingExportControllerTest extends AbstractPurchaseFlowTest {

    private static final String JULY = "from=2026-07-01&until=2026-07-31";
    private static final String JULY_BODY = "{\"periodFrom\":\"2026-07-01\",\"periodUntil\":\"2026-07-31\"}";

    private Map<String, String> unzip(byte[] zip) throws IOException {
        Map<String, String> files = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                files.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    /** Een verkochte reis met een vrijgegeven inkooppost van € 1.000 die handmatig is betaald. */
    private String soldTripWithPaidCost(String token) throws Exception {
        forceStatus(BOOKING_TP_4, "boeking");
        String costId = releasedCost(token, "1000.00", "BHZ-2026-0007");
        String installmentId = json(send(token, get("/api/booking-costs/" + costId), null))
                .get("installments").get(0).get("bookingCostInstallmentId").asText();
        send(token, post("/api/booking-cost-installments/" + installmentId + "/payments"),
                "{\"amount\":1000.00,\"paymentDate\":\"2026-07-15\"}").andExpect(status().isCreated());
        return costId;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Rapportage
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void reports_perSupplierAndPerPeriod() throws Exception {
        String token = managerToken();
        soldTripWithPaidCost(token);

        send(token, get("/api/reports/purchase/suppliers?" + JULY), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].supplierName").value("Boutique Hotel Zagreb"))
                .andExpect(jsonPath("$.rows[0].agreed").value(1000.00))
                .andExpect(jsonPath("$.rows[0].invoiced").value(1000.00))
                .andExpect(jsonPath("$.rows[0].paid").value(1000.00))
                .andExpect(jsonPath("$.rows[0].open").value(0))
                .andExpect(jsonPath("$.total.agreed").value(1000.00));

        send(token, get("/api/reports/purchase/period?" + JULY), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.bookingCount").value(1))
                .andExpect(jsonPath("$.total.sold").value(1685.00))
                .andExpect(jsonPath("$.total.purchased").value(1000.00))
                .andExpect(jsonPath("$.total.margin").value(685.00))
                .andExpect(jsonPath("$.total.marginPercentage").value(40.7))
                .andExpect(jsonPath("$.trips[0].bookingNumber").value("BK-2026-004"))
                .andExpect(jsonPath("$.trips[0].departure").value("2026-07-20"));

        send(token, get("/api/reports/purchase/period?from=2026-08-01&until=2026-08-31"), null)
                .andExpect(jsonPath("$.total.bookingCount").value(0));
        send(token, get("/api/reports/purchase/period?from=2026-08-01&until=2026-07-01"), null)
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Export
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void export_containsCsvAndInvoicePdf_andOnlyWhatIsNew() throws Exception {
        String token = managerToken();
        send(token, post("/api/accounting-exports"), JULY_BODY).andExpect(status().isConflict());
        String costId = soldTripWithPaidCost(token);
        // Een pdf bij de factuur.
        String invoiceId = json(send(token, get("/api/purchase-invoices"), null)).get(0).get("purchaseInvoiceId").asText();
        entityManager.flush();
        jdbcTemplate.update("UPDATE purchase_invoice SET file = ?, file_name = 'factuur.pdf', file_content_type = 'application/pdf' "
                + "WHERE purchase_invoice_id = ?::uuid", "%PDF-1.4 test".getBytes(StandardCharsets.UTF_8), invoiceId);
        entityManager.clear();

        JsonNode preview = json(send(token, get("/api/accounting-exports/preview?" + JULY), null).andExpect(status().isOk()));
        assertEquals(3, preview.get("itemCount").asInt(), "Factuur, betaling en reis");
        assertEquals(0, preview.get("correctionCount").asInt());

        JsonNode export = json(send(token, post("/api/accounting-exports"), JULY_BODY).andExpect(status().isCreated()));
        assertEquals(3, export.get("itemCount").asInt());
        byte[] zip = send(token, get("/api/accounting-exports/" + export.get("accountingExportId").asText() + "/file"), null)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=\"export-boekhouding-2026-07-01-tm-2026-07-31")))
                .andReturn().getResponse().getContentAsByteArray();
        Map<String, String> files = unzip(zip);
        assertTrue(files.containsKey("LEESMIJ.txt"));
        assertTrue(files.get("inkoopfacturen.csv").contains("BHZ-2026-0007;2026-07-01"));
        assertTrue(files.get("inkoopfacturen.csv").contains("facturen/Boutique-Hotel-Zagreb-BHZ-2026-0007.pdf"));
        assertEquals("%PDF-1.4 test", files.get("facturen/Boutique-Hotel-Zagreb-BHZ-2026-0007.pdf"));
        assertTrue(files.get("betalingen.csv").contains("2026-07-15;Boutique Hotel Zagreb;;1000,00;transfer"));
        assertTrue(files.get("marge-per-reis.csv").contains("BK-2026-004"));
        assertTrue(files.get("marge-per-reis.csv").contains("1685,00"));
        assertTrue(files.get("verkoop.csv").contains("accommodatie;1650,00;nee"));
        assertTrue(files.get("overzicht.csv").contains("Marge (voor btw);685,00"));

        send(token, get("/api/accounting-exports"), null)
                .andExpect(jsonPath("$[0].itemCount").value(3))
                .andExpect(jsonPath("$[0].createdByName").isNotEmpty());
        // Niets nieuw: een tweede export voor dezelfde periode heeft geen zin.
        send(token, post("/api/accounting-exports"), JULY_BODY).andExpect(status().isConflict());

        // De inkoopprijs verandert: de reis gaat mee als correctie. De prijswijziging zelf is van vandaag (december) en
        // hoort in de export van die maand.
        send(token, put("/api/booking-costs/" + costId), "{\"supplierId\":\"" + SUPPLIER_TP_3
                + "\",\"description\":\"Hotel\",\"category\":\"accommodatie\",\"purchasePrice\":1100.00}")
                .andExpect(status().isOk());
        JsonNode again = json(send(token, get("/api/accounting-exports/preview?" + JULY), null));
        assertTrue(again.get("correctionCount").asInt() >= 1, "De reis is gewijzigd na de export");
        JsonNode second = json(send(token, post("/api/accounting-exports"), JULY_BODY).andExpect(status().isCreated()));
        Map<String, String> secondFiles = unzip(send(token,
                get("/api/accounting-exports/" + second.get("accountingExportId").asText() + "/file"), null)
                .andReturn().getResponse().getContentAsByteArray());
        assertTrue(secondFiles.get("marge-per-reis.csv").contains("1100,00"));
        assertTrue(secondFiles.get("marge-per-reis.csv").contains(";ja"));
        assertEquals(1, secondFiles.get("prijswijzigingen.csv").split("\r\n").length, "Alleen de kop");
        JsonNode december = json(send(token, get("/api/accounting-exports/preview?from=2026-12-01&until=2026-12-31"), null));
        assertEquals(1, december.get("parts").get(4).get("newCount").asInt(), "De prijswijziging");
    }

    @Test
    void exportedPaymentRemovedLater_goesInTheNextExportAsWithdrawn() throws Exception {
        String token = managerToken();
        soldTripWithPaidCost(token);
        send(token, post("/api/accounting-exports"), JULY_BODY).andExpect(status().isCreated());
        entityManager.flush();
        String paymentId = jdbcTemplate.queryForObject("SELECT supplier_payment_id::text FROM supplier_payment "
                + "WHERE amount = 1000.00 AND payment_date = DATE '2026-07-15'", String.class);
        entityManager.clear();

        // Al geëxporteerd: niet weg, maar vervallen, zodat de boekhouding het kan terugdraaien.
        send(token, delete("/api/supplier-payments/" + paymentId), null).andExpect(status().is2xxSuccessful());
        entityManager.flush();
        assertEquals("FAILED", jdbcTemplate.queryForObject(
                "SELECT status FROM supplier_payment WHERE supplier_payment_id = ?::uuid", String.class, paymentId));

        JsonNode preview = json(send(token, get("/api/accounting-exports/preview?" + JULY), null));
        assertEquals(1, preview.get("parts").get(1).get("correctionCount").asInt(), "De vervallen betaling");
        JsonNode second = json(send(token, post("/api/accounting-exports"), JULY_BODY).andExpect(status().isCreated()));
        Map<String, String> files = unzip(send(token,
                get("/api/accounting-exports/" + second.get("accountingExportId").asText() + "/file"), null)
                .andReturn().getResponse().getContentAsByteArray());
        assertTrue(files.get("betalingen.csv").contains(";Vervallen"));
        assertTrue(files.get("betalingen.csv").contains("1000,00;ja;ja"), files.get("betalingen.csv"));

        // Eén keer melden is genoeg.
        JsonNode third = json(send(token, get("/api/accounting-exports/preview?" + JULY), null));
        assertEquals(0, third.get("parts").get(1).get("correctionCount").asInt());
    }

    @Test
    void preview_suggestsLastMonth() throws Exception {
        send(managerToken(), get("/api/accounting-exports/preview"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestedFrom").exists())
                .andExpect(jsonPath("$.parts.length()").value(5));
    }

    @Test
    void rights() throws Exception {
        String sophie = loginAndGetToken("sophie.vandijk", DEFAULT_PASSWORD);
        send(sophie, get("/api/accounting-exports"), null).andExpect(status().isForbidden());
        send(sophie, post("/api/accounting-exports"), JULY_BODY).andExpect(status().isForbidden());
        send(managerToken(), post("/api/accounting-exports"), "{}").andExpect(status().isBadRequest());
    }
}
