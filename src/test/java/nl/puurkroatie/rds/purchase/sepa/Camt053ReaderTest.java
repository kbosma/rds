package nl.puurkroatie.rds.purchase.sepa;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Camt053ReaderTest {

    private static final String HEAD_02 = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:camt.053.001.02\"><BkToCstmrStmt>"
            + "<GrpHdr><MsgId>1</MsgId><CreDtTm>2026-08-02T08:00:00</CreDtTm></GrpHdr>"
            + "<Stmt><Id>S1</Id><Acct><Id><IBAN>NL91 ABNA 0417 1643 00</IBAN></Id></Acct>";
    private static final String TAIL = "</Stmt></BkToCstmrStmt></Document>";

    private static List<Camt053Reader.Entry> entries(String body) {
        List<Camt053Reader.Statement> statements = Camt053Reader.read((HEAD_02 + body + TAIL).getBytes(StandardCharsets.UTF_8));
        assertEquals(1, statements.size());
        assertEquals("NL91ABNA0417164300", statements.get(0).accountIban());
        return statements.get(0).entries();
    }

    @Test
    void debitWithEndToEndId_version02() {
        List<Camt053Reader.Entry> entries = entries("""
                <Ntry><Amt Ccy="EUR">1000.00</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>BOOK</Sts>
                  <BookgDt><Dt>2026-08-01</Dt></BookgDt><AcctSvcrRef>BANK-1</AcctSvcrRef>
                  <NtryDtls><TxDtls><Refs><EndToEndId>RDSABC</EndToEndId></Refs>
                    <RltdPties><Cdtr><Nm>Boutique Hotel Zagreb d.o.o.</Nm></Cdtr>
                      <CdtrAcct><Id><IBAN>HR1210010051863000160</IBAN></Id></CdtrAcct></RltdPties>
                    <RmtInf><Ustrd>RDS betaalrun 01-08-2026</Ustrd><Ustrd>ref BHZ-77</Ustrd></RmtInf>
                  </TxDtls></NtryDtls></Ntry>
                """);
        Camt053Reader.Entry entry = entries.get(0);
        assertEquals(new BigDecimal("-1000.00"), entry.amount());
        assertTrue(entry.isDebit());
        assertFalse(entry.reversal());
        assertEquals(LocalDate.of(2026, 8, 1), entry.bookingDate());
        assertEquals("RDSABC", entry.endToEndId());
        assertEquals("HR1210010051863000160", entry.counterpartyIban());
        assertEquals("Boutique Hotel Zagreb d.o.o.", entry.counterpartyName());
        assertEquals("RDS betaalrun 01-08-2026 ref BHZ-77", entry.description());
        assertEquals("BANK-1", entry.bankReference());
        assertEquals("EUR", entry.currency());
    }

    @Test
    void version08_nameUnderPty_statusCode_andDateTime() {
        String xml = "<?xml version=\"1.0\"?><Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:camt.053.001.08\">"
                + "<BkToCstmrStmt><Stmt><Acct><Id><IBAN>NL91ABNA0417164300</IBAN></Id></Acct>"
                + "<Ntry><Amt Ccy=\"EUR\">55.10</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts><Cd>BOOK</Cd></Sts>"
                + "<BookgDt><DtTm>2026-08-03T10:15:00+02:00</DtTm></BookgDt>"
                + "<NtryDtls><TxDtls><Refs><EndToEndId>NOTPROVIDED</EndToEndId><AcctSvcrRef>TX-9</AcctSvcrRef></Refs>"
                + "<RltdPties><Cdtr><Pty><Nm>Kuća Maslina</Nm></Pty></Cdtr></RltdPties>"
                + "<RmtInf><Strd><CdtrRefInf><Ref>F-2026-118</Ref></CdtrRefInf></Strd></RmtInf>"
                + "</TxDtls></NtryDtls></Ntry></Stmt></BkToCstmrStmt></Document>";
        Camt053Reader.Entry entry = Camt053Reader.read(xml.getBytes(StandardCharsets.UTF_8)).get(0).entries().get(0);
        assertEquals(LocalDate.of(2026, 8, 3), entry.bookingDate());
        assertNull(entry.endToEndId(), "NOTPROVIDED is geen kenmerk");
        assertEquals("Kuća Maslina", entry.counterpartyName());
        assertEquals("F-2026-118", entry.description());
        assertEquals("TX-9", entry.bankReference());
    }

    @Test
    void creditAndReversal_counterpartyIsTheDebtor() {
        List<Camt053Reader.Entry> entries = entries("""
                <Ntry><Amt Ccy="EUR">250.00</Amt><CdtDbtInd>CRDT</CdtDbtInd><RvslInd>true</RvslInd><Sts>BOOK</Sts>
                  <BookgDt><Dt>2026-08-04</Dt></BookgDt><AcctSvcrRef>BANK-2</AcctSvcrRef>
                  <NtryDtls><TxDtls><Refs><EndToEndId>RDSXYZ</EndToEndId></Refs>
                    <RltdPties><Dbtr><Nm>Plavi Tours</Nm></Dbtr><DbtrAcct><Id><IBAN>HR1723600001101234565</IBAN></Id></DbtrAcct></RltdPties>
                  </TxDtls></NtryDtls></Ntry>
                """);
        Camt053Reader.Entry entry = entries.get(0);
        assertEquals(new BigDecimal("250.00"), entry.amount());
        assertTrue(entry.reversal());
        assertEquals("Plavi Tours", entry.counterpartyName());
        assertEquals("HR1723600001101234565", entry.counterpartyIban());
    }

    @Test
    void batchBooking_isSplitPerTransaction() {
        List<Camt053Reader.Entry> entries = entries("""
                <Ntry><Amt Ccy="EUR">300.00</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>BOOK</Sts>
                  <BookgDt><Dt>2026-08-05</Dt></BookgDt><AcctSvcrRef>BATCH-7</AcctSvcrRef>
                  <NtryDtls>
                    <TxDtls><Refs><EndToEndId>A</EndToEndId></Refs><AmtDtls><TxAmt><Amt Ccy="EUR">100.00</Amt></TxAmt></AmtDtls></TxDtls>
                    <TxDtls><Refs><EndToEndId>B</EndToEndId></Refs><AmtDtls><TxAmt><Amt Ccy="EUR">200.00</Amt></TxAmt></AmtDtls></TxDtls>
                  </NtryDtls></Ntry>
                """);
        assertEquals(2, entries.size());
        assertEquals(new BigDecimal("-100.00"), entries.get(0).amount());
        assertEquals("BATCH-7/1", entries.get(0).bankReference());
        assertEquals("B", entries.get(1).endToEndId());
        assertEquals("BATCH-7/2", entries.get(1).bankReference());
    }

    @Test
    void withoutBankReference_aStableReferenceIsDerived_andEqualLinesStayApart() {
        String line = """
                <Ntry><Amt Ccy="EUR">10.00</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>BOOK</Sts>
                  <BookgDt><Dt>2026-08-06</Dt></BookgDt><AddtlNtryInf>Bankkosten</AddtlNtryInf></Ntry>
                """;
        List<Camt053Reader.Entry> first = entries(line + line);
        List<Camt053Reader.Entry> again = entries(line + line);
        assertEquals("Bankkosten", first.get(0).description());
        assertNotEquals(first.get(0).bankReference(), first.get(1).bankReference());
        assertEquals(first.get(0).bankReference(), again.get(0).bankReference());
        assertEquals(first.get(1).bankReference(), again.get(1).bankReference());
    }

    @Test
    void pendingEntriesAreSkipped() {
        assertTrue(entries("""
                <Ntry><Amt Ccy="EUR">10.00</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>PDNG</Sts>
                  <BookgDt><Dt>2026-08-06</Dt></BookgDt></Ntry>
                """).isEmpty());
    }

    @Test
    void invalidFiles_areRefused() {
        assertThrows(IllegalArgumentException.class, () -> Camt053Reader.read(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> Camt053Reader.read("geen xml".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> Camt053Reader.read(
                "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pain.001.001.09\"><CstmrCdtTrfInitn/></Document>"
                        .getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void externalEntities_areNotResolved() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE Document [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<Document><BkToCstmrStmt><Stmt><Acct><Id><IBAN>&x;</IBAN></Id></Acct></Stmt></BkToCstmrStmt></Document>";
        assertThrows(IllegalArgumentException.class, () -> Camt053Reader.read(xxe.getBytes(StandardCharsets.UTF_8)));
    }
}
