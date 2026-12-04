package nl.puurkroatie.rds.purchase.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Afletteren met het bankafschrift (fase 3, §9): automatisch koppelen via het betaalkenmerk, terugboekingen, de lijst
 * "nog te koppelen" met voorstellen, handmatig koppelen aan een overboeking of aan termijnen, en negeren.
 */
class BankStatementControllerTest extends AbstractPurchaseFlowTest {

    // ---------------------------------------------------------------------------------------------------------------
    // Hulpjes
    // ---------------------------------------------------------------------------------------------------------------

    private static String camt(String account, String... entries) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:camt.053.001.02\"><BkToCstmrStmt><Stmt>"
                + "<Acct><Id><IBAN>" + account + "</IBAN></Id></Acct>" + String.join("", entries)
                + "</Stmt></BkToCstmrStmt></Document>";
    }

    /** Een geboekte regel; {@code amount} positief, {@code debit} bepaalt de richting. */
    private static String entry(String reference, String amount, boolean debit, boolean reversal, String endToEndId,
                                String counterpartyIban, String description) {
        String party = debit ? "Cdtr" : "Dbtr";
        return "<Ntry><Amt Ccy=\"EUR\">" + amount + "</Amt><CdtDbtInd>" + (debit ? "DBIT" : "CRDT") + "</CdtDbtInd>"
                + (reversal ? "<RvslInd>true</RvslInd>" : "") + "<Sts>BOOK</Sts><BookgDt><Dt>2026-08-03</Dt></BookgDt>"
                + "<AcctSvcrRef>" + reference + "</AcctSvcrRef><NtryDtls><TxDtls>"
                + (endToEndId == null ? "" : "<Refs><EndToEndId>" + endToEndId + "</EndToEndId></Refs>")
                + "<RltdPties><" + party + "><Nm>Boutique Hotel Zagreb</Nm></" + party + ">"
                + (counterpartyIban == null ? "" : "<" + party + "Acct><Id><IBAN>" + counterpartyIban + "</IBAN></Id></" + party + "Acct>")
                + "</RltdPties>"
                + (description == null ? "" : "<RmtInf><Ustrd>" + description + "</Ustrd></RmtInf>")
                + "</TxDtls></NtryDtls></Ntry>";
    }

    private ResultActions upload(String token, String xml) throws Exception {
        return mockMvc.perform(multipart("/api/bank-statements")
                .file(new MockMultipartFile("file", "afschrift.xml", "application/xml", xml.getBytes(StandardCharsets.UTF_8)))
                .header("Authorization", "Bearer " + token));
    }

    /** Een betaalrun met één overboeking, goedgekeurd en met bestand: de overboeking is verstuurd. */
    private JsonNode sentBatch(String token, String price) throws Exception {
        bankAccount(token);
        supplierIban(token);
        String costId = releasedCost(token, price);
        JsonNode batch = createBatch(token);
        String id = batch.get("paymentBatchId").asText();
        send(token, put("/api/payment-batches/" + id + "/approve"), null).andExpect(status().isOk());
        send(token, get("/api/payment-batches/" + id + "/pain001"), null).andExpect(status().isOk());
        ((com.fasterxml.jackson.databind.node.ObjectNode) batch).put("costId", costId);
        return batch;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Automatisch koppelen
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void debitWithKnownEndToEndId_marksTheTransferPaid_andCompletesTheRun() throws Exception {
        String token = managerToken();
        JsonNode batch = sentBatch(token, "1000.00");
        String batchId = batch.get("paymentBatchId").asText();
        String endToEndId = batch.get("payments").get(0).get("endToEndId").asText();
        String xml = camt(ORG_IBAN,
                entry("B-1", "1000.00", true, false, endToEndId, SUPPLIER_IBAN, "RDS betaalrun"),
                entry("B-2", "1650.00", false, false, null, "NL20INGB0001234567", "Mollie uitbetaling"),
                entry("B-3", "12.50", true, false, null, null, "Bankkosten"));

        upload(token, xml).andExpect(status().isCreated())
                .andExpect(jsonPath("$.lines").value(3))
                .andExpect(jsonPath("$.paid").value(1))
                .andExpect(jsonPath("$.skipped").value(1))
                .andExpect(jsonPath("$.toLink").value(1))
                .andExpect(jsonPath("$.accountIbans[0]").value(ORG_IBAN));

        send(token, get("/api/payment-batches/" + batchId), null)
                .andExpect(jsonPath("$.status").value("completed"))
                .andExpect(jsonPath("$.payments[0].status").value("paid"))
                .andExpect(jsonPath("$.payments[0].paymentDate").value("2026-08-03"));
        send(token, get("/api/booking-costs/" + batch.get("costId").asText()), null)
                .andExpect(jsonPath("$.installments[0].status").value("paid"));

        // Hetzelfde afschrift nog eens: niets dubbel.
        upload(token, xml).andExpect(status().isCreated())
                .andExpect(jsonPath("$.alreadyImported").value(2))
                .andExpect(jsonPath("$.paid").value(0));
        send(token, get("/api/bank-transactions"), null)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].description").value("Bankkosten"));
        send(token, get("/api/bank-transactions?status=handled"), null)
                .andExpect(jsonPath("$[0].matchType").value("automatic"))
                .andExpect(jsonPath("$[0].supplierName").value("Boutique Hotel Zagreb"));
        send(token, get("/api/bank-transactions/count"), null).andExpect(jsonPath("$.open").value(1));
    }

    @Test
    void alreadyMarkedPaidByHand_isConfirmedAndLinked() throws Exception {
        String token = managerToken();
        JsonNode batch = sentBatch(token, "300.00");
        String id = batch.get("paymentBatchId").asText();
        send(token, put("/api/payment-batches/" + id + "/paid"), "{\"paymentDate\":\"2026-08-01\"}").andExpect(status().isOk());
        String endToEndId = batch.get("payments").get(0).get("endToEndId").asText();
        upload(token, camt(ORG_IBAN, entry("C-1", "300.00", true, false, endToEndId, SUPPLIER_IBAN, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paid").value(0))
                .andExpect(jsonPath("$.confirmed").value(1))
                .andExpect(jsonPath("$.toLink").value(0));
        send(token, get("/api/bank-transactions?status=handled"), null)
                .andExpect(jsonPath("$[0].matchType").value("automatic"));
    }

    @Test
    void reversal_marksTheTransferFailed_andReleasesTheInstallment() throws Exception {
        String token = managerToken();
        JsonNode batch = sentBatch(token, "250.00");
        String endToEndId = batch.get("payments").get(0).get("endToEndId").asText();
        upload(token, camt(ORG_IBAN, entry("R-1", "250.00", true, false, endToEndId, SUPPLIER_IBAN, null)))
                .andExpect(jsonPath("$.paid").value(1));
        upload(token, camt(ORG_IBAN, entry("R-2", "250.00", false, true, endToEndId, SUPPLIER_IBAN, "IBAN onbekend")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reversed").value(1))
                .andExpect(jsonPath("$.reversedSuppliers[0]").value("Boutique Hotel Zagreb"));
        send(token, get("/api/booking-costs/" + batch.get("costId").asText()), null)
                .andExpect(jsonPath("$.installments[0].status").value("released"));
        JsonNode reversal = json(send(token, get("/api/bank-transactions?status=handled"), null)).get(0);
        assertEquals("reversal", reversal.get("matchType").asText());
        String reversalId = reversal.get("bankTransactionId").asText();
        send(token, put("/api/bank-transactions/" + reversalId + "/unlink"), null).andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nog te koppelen
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void debitWithoutReference_suggestsTheSentTransfer_andLinkingMarksItPaid() throws Exception {
        String token = managerToken();
        JsonNode batch = sentBatch(token, "400.00");
        String batchId = batch.get("paymentBatchId").asText();
        String paymentId = batch.get("payments").get(0).get("supplierPaymentId").asText();
        upload(token, camt(ORG_IBAN, entry("N-1", "400.00", true, false, null, SUPPLIER_IBAN, "Hotel juli")))
                .andExpect(jsonPath("$.toLink").value(1));

        JsonNode open = json(send(token, get("/api/bank-transactions"), null)).get(0);
        assertEquals("Boutique Hotel Zagreb", open.get("supplierName").asText(), "Herkend aan het IBAN");
        JsonNode suggestion = open.get("suggestions").get(0);
        assertEquals("payment", suggestion.get("kind").asText());
        assertEquals(paymentId, suggestion.get("supplierPaymentId").asText());

        String id = open.get("bankTransactionId").asText();
        send(token, put("/api/bank-transactions/" + id + "/link"), "{\"supplierPaymentId\":\"" + paymentId + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchType").value("payment"));
        send(token, get("/api/payment-batches/" + batchId), null).andExpect(jsonPath("$.status").value("completed"));

        // Loskoppelen: de overboeking is weer verstuurd, de run niet meer afgerond.
        send(token, put("/api/bank-transactions/" + id + "/unlink"), null).andExpect(status().isOk());
        send(token, get("/api/payment-batches/" + batchId), null)
                .andExpect(jsonPath("$.status").value("file_created"))
                .andExpect(jsonPath("$.payments[0].status").value("sent"));
    }

    @Test
    void paidOutsideRds_suggestsTheInvoice_andLinkingPaysItsInstallments() throws Exception {
        String token = managerToken();
        supplierIban(token);
        String costId = releasedCost(token, "300.00", "BHZ-2026-0042");
        upload(token, camt("NL20INGB0001234567",
                entry("I-1", "300.00", true, false, null, null, "Factuur BHZ-2026-0042")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.toLink").value(1));

        JsonNode open = json(send(token, get("/api/bank-transactions"), null)).get(0);
        JsonNode suggestion = open.get("suggestions").get(0);
        assertEquals("invoice", suggestion.get("kind").asText(), "Herkend aan het factuurnummer in de omschrijving");
        assertEquals("BHZ-2026-0042", suggestion.get("invoiceNumber").asText());
        String id = open.get("bankTransactionId").asText();

        JsonNode linkable = json(send(token, get("/api/bank-transactions/" + id + "/linkable?supplierId=" + SUPPLIER_TP_3), null));
        assertEquals(1, linkable.size());
        assertEquals(300.00, linkable.get(0).get("payable").asDouble());
        String installmentId = linkable.get(0).get("bookingCostInstallmentId").asText();

        send(token, put("/api/bank-transactions/" + id + "/link"), "{\"installmentIds\":[]}").andExpect(status().isBadRequest());
        send(token, put("/api/bank-transactions/" + id + "/link"), "{\"installmentIds\":[\"" + installmentId + "\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchType").value("installments"));
        send(token, get("/api/booking-costs/" + costId), null)
                .andExpect(jsonPath("$.installments[0].status").value("paid"))
                .andExpect(jsonPath("$.paidAmount").value(300.00));

        send(token, put("/api/bank-transactions/" + id + "/unlink"), null).andExpect(status().isOk());
        send(token, get("/api/booking-costs/" + costId), null)
                .andExpect(jsonPath("$.installments[0].status").value("released"));
    }

    @Test
    void linkingInstallments_amountMustAddUp() throws Exception {
        String token = managerToken();
        releasedCost(token, "300.00");
        upload(token, camt(ORG_IBAN, entry("A-1", "350.00", true, false, null, null, null))).andExpect(status().isCreated());
        String id = json(send(token, get("/api/bank-transactions"), null)).get(0).get("bankTransactionId").asText();
        String installmentId = json(send(token, get("/api/bank-transactions/" + id + "/linkable?supplierId=" + SUPPLIER_TP_3), null))
                .get(0).get("bookingCostInstallmentId").asText();
        send(token, put("/api/bank-transactions/" + id + "/link"), "{\"installmentIds\":[\"" + installmentId + "\"]}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("50.00")));
    }

    @Test
    void ignore_andUndo() throws Exception {
        String token = managerToken();
        upload(token, camt(ORG_IBAN, entry("G-1", "12.50", true, false, null, null, "Bankkosten"))).andExpect(status().isCreated());
        String id = json(send(token, get("/api/bank-transactions"), null)).get(0).get("bankTransactionId").asText();
        send(token, put("/api/bank-transactions/" + id + "/ignore"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.ignored").value(true));
        send(token, get("/api/bank-transactions"), null).andExpect(jsonPath("$", hasSize(0)));
        send(token, get("/api/bank-transactions?includeIgnored=true"), null).andExpect(jsonPath("$", hasSize(1)));
        send(token, put("/api/bank-transactions/" + id + "/unignore"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.ignored").value(false));
        send(token, get("/api/bank-transactions"), null).andExpect(jsonPath("$", hasSize(1)));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Controles en rechten
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void statementOfAnotherAccount_isRefused_onceAccountsAreKnown() throws Exception {
        String token = managerToken();
        bankAccount(token);
        upload(token, camt("NL20INGB0001234567", entry("X-1", "1.00", true, false, null, null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("NL20INGB0001234567")));
        upload(token, "<geen-afschrift/>").andExpect(status().isBadRequest());
    }

    @Test
    void rights_andTenants() throws Exception {
        String xml = camt(ORG_IBAN, entry("T-1", "5.00", true, false, null, null, null));
        upload(loginAndGetToken("sophie.vandijk", DEFAULT_PASSWORD), xml).andExpect(status().isForbidden());
        upload(managerToken(), xml).andExpect(status().isCreated());
        String id = json(send(managerToken(), get("/api/bank-transactions"), null)).get(0).get("bankTransactionId").asText();

        String other = loginAndGetToken("wendy.vos", DEFAULT_PASSWORD);
        JsonNode theirs = json(send(other, get("/api/bank-transactions"), null).andExpect(status().isOk()));
        assertTrue(theirs.isEmpty(), "Een andere organisatie ziet de regels niet");
        send(other, put("/api/bank-transactions/" + id + "/ignore"), null).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Na review: dubbel afschrijven, kenmerk per rekening, terugboekingen, tegoeden, andere organisatie
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void secondDebitForTheSameTransfer_isNotConfirmedButGoesToLink() throws Exception {
        String token = managerToken();
        JsonNode batch = sentBatch(token, "400.00");
        String endToEndId = batch.get("payments").get(0).get("endToEndId").asText();
        upload(token, camt(ORG_IBAN, entry("D-1", "400.00", true, false, endToEndId, SUPPLIER_IBAN, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paid").value(1));

        // De bank voert hem nog eens uit: dat is een dubbele betaling, geen bevestiging.
        upload(token, camt(ORG_IBAN, entry("D-2", "400.00", true, false, endToEndId, SUPPLIER_IBAN, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paid").value(0))
                .andExpect(jsonPath("$.confirmed").value(0))
                .andExpect(jsonPath("$.toLink").value(1));
        send(token, get("/api/bank-transactions"), null)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].endToEndId").value(endToEndId));
    }

    @Test
    void sameBankReferenceOnAnotherOwnAccount_isStillImported() throws Exception {
        String token = managerToken();
        bankAccount(token);
        send(token, post("/api/organization-bank-accounts"),
                "{\"iban\":\"NL44RABO0123456789\",\"accountHolder\":\"TechPartner BV\",\"isDefault\":false}")
                .andExpect(status().isCreated());
        upload(token, camt(ORG_IBAN, entry("000123", "12.50", true, false, null, null, "Bankkosten ABN")))
                .andExpect(jsonPath("$.toLink").value(1));
        upload(token, camt("NL44RABO0123456789", entry("000123", "9.00", true, false, null, null, "Bankkosten Rabo")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alreadyImported").value(0))
                .andExpect(jsonPath("$.toLink").value(1));
        send(token, get("/api/bank-transactions"), null).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void debitWithReversalIndicator_isNotTreatedAsAReturn() throws Exception {
        String token = managerToken();
        JsonNode batch = sentBatch(token, "500.00");
        String batchId = batch.get("paymentBatchId").asText();
        String endToEndId = batch.get("payments").get(0).get("endToEndId").asText();
        upload(token, camt(ORG_IBAN, entry("R-1", "500.00", false, false, endToEndId, SUPPLIER_IBAN, "Retour")))
                .andExpect(jsonPath("$.reversed").value(1));

        // De bank draait haar terugboeking terug: het geld is toch weg. Een medewerker kijkt ernaar.
        upload(token, camt(ORG_IBAN, entry("R-2", "500.00", true, true, endToEndId, SUPPLIER_IBAN, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reversed").value(0))
                .andExpect(jsonPath("$.toLink").value(1));
        send(token, get("/api/payment-batches/" + batchId), null)
                .andExpect(jsonPath("$.payments[0].status").value("failed"));
    }

    @Test
    void refundFromSupplier_isKeptAndCanBeLinkedToTheCredit() throws Exception {
        String token = managerToken();
        bankAccount(token);
        supplierIban(token);
        String costId = releasedCost(token, "1000.00");
        String installmentId = json(send(token, get("/api/booking-costs/" + costId), null))
                .get("installments").get(0).get("bookingCostInstallmentId").asText();
        send(token, post("/api/booking-cost-installments/" + installmentId + "/payments"),
                "{\"amount\":1000.00,\"paymentDate\":\"2026-07-15\"}").andExpect(status().isCreated());
        JsonNode cost = json(send(token, put("/api/booking-costs/" + costId), "{\"supplierId\":\"" + SUPPLIER_TP_3
                + "\",\"description\":\"Hotel\",\"category\":\"accommodatie\",\"purchasePrice\":950.00}")
                .andExpect(status().isOk()));
        String creditId = cost.get("installments").get(1).get("bookingCostInstallmentId").asText();

        upload(token, camt(ORG_IBAN,
                entry("T-1", "50.00", false, false, null, SUPPLIER_IBAN, "Terugbetaling"),
                entry("T-2", "75.00", false, false, null, "NL20INGB0001234567", "Boeker")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.skipped").value(1))
                .andExpect(jsonPath("$.toLink").value(1));
        JsonNode open = json(send(token, get("/api/bank-transactions"), null)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].supplierName").value("Boutique Hotel Zagreb")));
        String lineId = open.get(0).get("bankTransactionId").asText();

        send(token, get("/api/bank-transactions/" + lineId + "/linkable?supplierId=" + SUPPLIER_TP_3), null)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].bookingCostInstallmentId").value(creditId))
                .andExpect(jsonPath("$[0].payable").value(-50.00));
        send(token, put("/api/bank-transactions/" + lineId + "/link"), "{\"installmentIds\":[\"" + creditId + "\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchType").value("installments"));
        send(token, get("/api/booking-costs/" + costId), null)
                .andExpect(jsonPath("$.installments[1].status").value("paid"))
                .andExpect(jsonPath("$.openAmount").value(0));
        // Een bijschrijving hoort niet bij een overboeking uit een betaalrun.
        send(token, put("/api/bank-transactions/" + lineId + "/unlink"), null).andExpect(status().isOk());
        send(token, put("/api/bank-transactions/" + lineId + "/link"),
                "{\"supplierPaymentId\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isConflict());
    }

    @Test
    void platformAdmin_cannotChangeLinesOfAnotherOrganization() throws Exception {
        String token = managerToken();
        bankAccount(token);
        upload(token, camt(ORG_IBAN, entry("A-1", "12.50", true, false, null, null, "Bankkosten")))
                .andExpect(status().isCreated());
        String lineId = json(send(token, get("/api/bank-transactions"), null)).get(0).get("bankTransactionId").asText();

        String admin = adminToken();
        send(admin, put("/api/bank-transactions/" + lineId + "/ignore"), null).andExpect(status().isForbidden());
        send(admin, put("/api/bank-transactions/" + lineId + "/link"), "{\"installmentIds\":[\"" + UUID.randomUUID() + "\"]}")
                .andExpect(status().isForbidden());
    }
}
