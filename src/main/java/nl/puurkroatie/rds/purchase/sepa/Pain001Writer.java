package nl.puurkroatie.rds.purchase.sepa;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Maakt het betaalbestand: SEPA-overboekingen in pain.001.001.09 (§7.5). Altijd losse afschrijvingen
 * ({@code BtchBookg = false}), zodat elke overboeking met haar betaalkenmerk op het afschrift staat. Tekst wordt
 * omgezet naar de SEPA-tekenset; een adres gaat alleen mee als het gestructureerd bekend is.
 */
public final class Pain001Writer {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pain.001.001.09";

    /** Max. lengte van een naam volgens de EPC-richtlijnen. */
    private static final int NAME_LENGTH = 70;
    private static final int REMITTANCE_LENGTH = 140;

    /** De run: berichtkenmerk, wanneer gemaakt, uitvoeringsdatum en de rekening waarvan betaald wordt. */
    public record Batch(String messageId, LocalDateTime createdAt, LocalDate executionDate, String debtorName,
                        String debtorIban, String debtorBic, List<Transfer> transfers) {
    }

    /** Eén overboeking. {@code address} mag leeg zijn. */
    public record Transfer(String endToEndId, BigDecimal amount, String creditorName, String creditorIban,
                           String creditorBic, Address address, String remittanceInfo) {
    }

    /** Gestructureerd adres; {@code country} is een ISO-landcode van twee letters. */
    public record Address(String street, String buildingNumber, String postCode, String town, String country) {
    }

    private Pain001Writer() {
    }

    public static byte[] write(Batch batch) {
        if (batch.transfers().isEmpty()) {
            throw new IllegalArgumentException("Een betaalbestand heeft minstens één overboeking");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document doc = factory.newDocumentBuilder().newDocument();
            Element root = doc.createElementNS(NAMESPACE, "Document");
            doc.appendChild(root);
            Element initiation = child(doc, root, "CstmrCdtTrfInitn");

            String count = String.valueOf(batch.transfers().size());
            String sum = amount(batch.transfers().stream().map(Transfer::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
            String debtorName = SepaText.clean(batch.debtorName(), NAME_LENGTH);

            Element header = child(doc, initiation, "GrpHdr");
            text(doc, header, "MsgId", batch.messageId());
            text(doc, header, "CreDtTm", batch.createdAt().withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            text(doc, header, "NbOfTxs", count);
            text(doc, header, "CtrlSum", sum);
            text(doc, child(doc, header, "InitgPty"), "Nm", debtorName);

            Element info = child(doc, initiation, "PmtInf");
            text(doc, info, "PmtInfId", batch.messageId());
            text(doc, info, "PmtMtd", "TRF");
            text(doc, info, "BtchBookg", "false");
            text(doc, info, "NbOfTxs", count);
            text(doc, info, "CtrlSum", sum);
            text(doc, child(doc, child(doc, info, "PmtTpInf"), "SvcLvl"), "Cd", "SEPA");
            text(doc, child(doc, info, "ReqdExctnDt"), "Dt", batch.executionDate().toString());
            text(doc, child(doc, info, "Dbtr"), "Nm", debtorName);
            text(doc, child(doc, child(doc, info, "DbtrAcct"), "Id"), "IBAN", batch.debtorIban());
            agent(doc, info, "DbtrAgt", batch.debtorBic(), true);
            text(doc, info, "ChrgBr", "SLEV");

            for (Transfer transfer : batch.transfers()) {
                Element tx = child(doc, info, "CdtTrfTxInf");
                text(doc, child(doc, tx, "PmtId"), "EndToEndId", transfer.endToEndId());
                Element amount = text(doc, child(doc, tx, "Amt"), "InstdAmt", amount(transfer.amount()));
                amount.setAttribute("Ccy", "EUR");
                agent(doc, tx, "CdtrAgt", transfer.creditorBic(), false);
                Element creditor = child(doc, tx, "Cdtr");
                text(doc, creditor, "Nm", SepaText.clean(transfer.creditorName(), NAME_LENGTH));
                address(doc, creditor, transfer.address());
                text(doc, child(doc, child(doc, tx, "CdtrAcct"), "Id"), "IBAN", transfer.creditorIban());
                String remittance = SepaText.clean(transfer.remittanceInfo(), REMITTANCE_LENGTH);
                if (remittance != null && !remittance.isEmpty()) {
                    text(doc, child(doc, tx, "RmtInf"), "Ustrd", remittance);
                }
            }
            return serialize(doc);
        } catch (ParserConfigurationException | TransformerException e) {
            throw new IllegalStateException("Het betaalbestand kon niet worden gemaakt", e);
        }
    }

    /** Agent met BIC; zonder BIC bij de betaler "NOTPROVIDED" (verplicht element), bij de ontvanger weglaten (IBAN-only). */
    private static void agent(Document doc, Element parent, String name, String bic, boolean required) {
        if (bic != null && !bic.isBlank()) {
            text(doc, child(doc, child(doc, parent, name), "FinInstnId"), "BICFI", bic);
        } else if (required) {
            text(doc, child(doc, child(doc, child(doc, parent, name), "FinInstnId"), "Othr"), "Id", "NOTPROVIDED");
        }
    }

    private static void address(Document doc, Element creditor, Address address) {
        if (address == null || address.town() == null || address.country() == null) {
            return;
        }
        Element postal = child(doc, creditor, "PstlAdr");
        optional(doc, postal, "StrtNm", SepaText.clean(address.street(), 70));
        optional(doc, postal, "BldgNb", SepaText.clean(address.buildingNumber(), 16));
        optional(doc, postal, "PstCd", SepaText.clean(address.postCode(), 16));
        text(doc, postal, "TwnNm", SepaText.clean(address.town(), 35));
        text(doc, postal, "Ctry", address.country());
    }

    private static Element child(Document doc, Element parent, String name) {
        Element element = doc.createElementNS(NAMESPACE, name);
        parent.appendChild(element);
        return element;
    }

    private static Element text(Document doc, Element parent, String name, String value) {
        Element element = child(doc, parent, name);
        element.setTextContent(value);
        return element;
    }

    private static void optional(Document doc, Element parent, String name, String value) {
        if (value != null && !value.isBlank()) {
            text(doc, parent, name, value);
        }
    }

    private static String amount(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static byte[] serialize(Document doc) throws TransformerException {
        TransformerFactory factory = TransformerFactory.newInstance();
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        Transformer transformer = factory.newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        transformer.transform(new DOMSource(doc), new StreamResult(out));
        return out.toByteArray();
    }
}
