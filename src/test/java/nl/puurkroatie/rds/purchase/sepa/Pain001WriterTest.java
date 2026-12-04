package nl.puurkroatie.rds.purchase.sepa;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class Pain001WriterTest {

    private Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
    }

    private String value(Document doc, String path) throws Exception {
        XPath xpath = XPathFactory.newInstance().newXPath();
        return xpath.evaluate(path, doc);
    }

    @Test
    void writesSepaCreditTransfers() throws Exception {
        byte[] xml = Pain001Writer.write(new Pain001Writer.Batch("RDS123", LocalDateTime.of(2026, 12, 3, 10, 0, 5, 123),
                LocalDate.of(2026, 12, 4), "Puurkroatie B.V.", "NL91ABNA0417164300", null, List.of(
                new Pain001Writer.Transfer("RDSE2E1", new BigDecimal("2150"), "Kuća Maslina d.o.o.",
                        "HR1210010051863000160", "ZABAHR2X",
                        new Pain001Writer.Address("Obala", "12a", "21000", "Split", "HR"),
                        "RDS betaalrun 04-12-2026 ref VM-118 VM-123"),
                new Pain001Writer.Transfer("RDSE2E2", new BigDecimal("99.5"), "Plavi Tours", "HR1210010051863000160",
                        null, null, null))));
        Document doc = parse(xml);

        assertEquals("urn:iso:std:iso:20022:tech:xsd:pain.001.001.09", doc.getDocumentElement().getNamespaceURI());
        assertEquals("2", value(doc, "/*[local-name()='Document']/*/*[local-name()='GrpHdr']/*[local-name()='NbOfTxs']"));
        assertEquals("2249.50", value(doc, "//*[local-name()='GrpHdr']/*[local-name()='CtrlSum']"));
        assertEquals("2026-12-03T10:00:05", value(doc, "//*[local-name()='CreDtTm']"));
        assertEquals("false", value(doc, "//*[local-name()='BtchBookg']"));
        assertEquals("2026-12-04", value(doc, "//*[local-name()='ReqdExctnDt']/*[local-name()='Dt']"));
        assertEquals("NOTPROVIDED", value(doc, "//*[local-name()='DbtrAgt']//*[local-name()='Id']"));
        assertEquals("SLEV", value(doc, "//*[local-name()='ChrgBr']"));

        String first = "//*[local-name()='CdtTrfTxInf'][1]";
        assertEquals("RDSE2E1", value(doc, first + "//*[local-name()='EndToEndId']"));
        assertEquals("2150.00", value(doc, first + "//*[local-name()='InstdAmt']"));
        assertEquals("EUR", value(doc, first + "//*[local-name()='InstdAmt']/@Ccy"));
        assertEquals("Kuca Maslina d.o.o.", value(doc, first + "/*[local-name()='Cdtr']/*[local-name()='Nm']"));
        assertEquals("Split", value(doc, first + "//*[local-name()='TwnNm']"));
        assertEquals("HR", value(doc, first + "//*[local-name()='Ctry']"));
        assertEquals("ZABAHR2X", value(doc, first + "//*[local-name()='BICFI']"));

        String second = "//*[local-name()='CdtTrfTxInf'][2]";
        assertEquals("0", value(doc, "count(" + second + "//*[local-name()='CdtrAgt'])"), "Zonder BIC: alleen IBAN");
        assertEquals("0", value(doc, "count(" + second + "//*[local-name()='PstlAdr'])"), "Geen adres: weglaten");
        assertEquals("0", value(doc, "count(" + second + "//*[local-name()='RmtInf'])"));
    }

    @Test
    void withoutTransfers_isRefused() {
        assertThrows(IllegalArgumentException.class, () -> Pain001Writer.write(new Pain001Writer.Batch("X",
                LocalDateTime.now(), LocalDate.now(), "A", "NL91ABNA0417164300", null, List.of())));
    }
}
