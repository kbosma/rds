package nl.puurkroatie.rds.purchase.sepa;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Leest een bankafschrift in camt.053 (§9): alle versies (001.02 tot en met 001.08), omdat banken verschillende versies
 * leveren. Elementen worden op hun lokale naam gezocht; de versie (namespace) maakt dus niet uit. Een boeking met
 * meerdere transacties (een verzamelboeking) wordt in losse regels gesplitst.
 *
 * <p>Het bestand komt van buiten: DTD's en externe entiteiten zijn uitgeschakeld (geen XXE).
 */
public final class Camt053Reader {

    /** Wat banken invullen als er geen betaalkenmerk is. */
    private static final String NOT_PROVIDED = "NOTPROVIDED";
    private static final int DESCRIPTION_LENGTH = 500;
    private static final int NAME_LENGTH = 140;

    /** Eén afschrift: de eigen rekening en de regels erop. */
    public record Statement(String accountIban, List<Entry> entries) {
    }

    /**
     * Eén regel van het afschrift.
     *
     * @param amount        negatief = afschrijving, positief = bijschrijving
     * @param reversal      de bank draait een eerdere boeking terug (RvslInd)
     * @param bankReference uniek kenmerk van de bank, of afgeleid van de inhoud als de bank er geen geeft
     */
    public record Entry(LocalDate bookingDate, BigDecimal amount, String currency, boolean reversal, String endToEndId,
                        String counterpartyIban, String counterpartyName, String description, String bankReference) {

        public boolean isDebit() {
            return amount.signum() < 0;
        }
    }

    private Camt053Reader() {
    }

    /** Leest alle afschriften uit het bestand; een ongeldig of leeg bestand geeft een {@link IllegalArgumentException}. */
    public static List<Statement> read(byte[] content) {
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("Het bestand is leeg");
        }
        Document doc = parse(content);
        Element root = doc.getDocumentElement();
        List<Element> statements = descendants(root, "Stmt");
        if (!"Document".equals(root.getLocalName()) || child(root, "BkToCstmrStmt") == null || statements.isEmpty()) {
            throw new IllegalArgumentException("Dit is geen bankafschrift in camt.053-formaat");
        }
        List<Statement> result = new ArrayList<>();
        for (Element statement : statements) {
            String iban = Iban.normalize(text(path(statement, "Acct", "Id", "IBAN")));
            if (iban == null) {
                throw new IllegalArgumentException("In het afschrift staat geen IBAN van de rekening");
            }
            List<Entry> entries = new ArrayList<>();
            Map<String, Integer> seen = new HashMap<>();
            for (Element entry : children(statement, "Ntry")) {
                entries.addAll(entries(iban, entry, seen));
            }
            result.add(new Statement(iban, entries));
        }
        return result;
    }

    private static List<Entry> entries(String accountIban, Element entry, Map<String, Integer> seen) {
        String status = text(path(entry, "Sts", "Cd"));
        if (status == null) {
            status = text(child(entry, "Sts"));
        }
        if (status != null && !"BOOK".equalsIgnoreCase(status)) {
            return List.of();                       // nog niet geboekt (PDNG/INFO): komt in een later afschrift
        }
        Element amountElement = child(entry, "Amt");
        BigDecimal entryAmount = amount(amountElement);
        String currency = amountElement == null ? null : amountElement.getAttribute("Ccy");
        boolean debit = "DBIT".equals(text(child(entry, "CdtDbtInd")));
        boolean reversal = "true".equalsIgnoreCase(text(child(entry, "RvslInd")));
        LocalDate date = date(child(entry, "BookgDt"));
        if (date == null) {
            date = date(child(entry, "ValDt"));
        }
        if (date == null) {
            throw new IllegalArgumentException("Een regel in het afschrift heeft geen boekdatum");
        }
        String entryReference = text(child(entry, "AcctSvcrRef"));
        String entryInfo = text(child(entry, "AddtlNtryInf"));

        List<Element> details = new ArrayList<>();
        for (Element entryDetails : children(entry, "NtryDtls")) {
            details.addAll(children(entryDetails, "TxDtls"));
        }
        if (details.isEmpty()) {
            details.add(null);
        }
        boolean split = details.size() > 1;
        List<Entry> result = new ArrayList<>();
        for (int i = 0; i < details.size(); i++) {
            Element tx = details.get(i);
            BigDecimal amount = split ? transactionAmount(tx) : entryAmount;
            if (amount == null) {
                amount = entryAmount;
            }
            boolean txDebit = debit;
            String txIndicator = text(child(tx, "CdtDbtInd"));
            if (split && txIndicator != null) {
                txDebit = "DBIT".equals(txIndicator);
            }
            BigDecimal signed = txDebit ? amount.negate() : amount;

            String endToEndId = text(path(tx, "Refs", "EndToEndId"));
            if (endToEndId != null && NOT_PROVIDED.equalsIgnoreCase(endToEndId)) {
                endToEndId = null;
            }
            // De tegenpartij: bij een afschrijving de ontvanger, bij een bijschrijving de betaler.
            String party = txDebit ? "Cdtr" : "Dbtr";
            Element related = child(tx, "RltdPties");
            String counterpartyIban = Iban.normalize(text(path(related, party + "Acct", "Id", "IBAN")));
            String counterpartyName = cut(firstText(child(related, party), "Nm"), NAME_LENGTH);
            String description = cut(description(tx, entryInfo), DESCRIPTION_LENGTH);

            String reference = entryReference != null ? entryReference : text(path(tx, "Refs", "AcctSvcrRef"));
            if (reference == null) {
                reference = derivedReference(accountIban, date, signed, endToEndId, counterpartyIban, description, seen);
            } else if (split) {
                reference = reference + "/" + (i + 1);
            }
            result.add(new Entry(date, signed, currency, reversal, endToEndId, counterpartyIban, counterpartyName,
                    description, cut(reference, 120)));
        }
        return result;
    }

    private static BigDecimal transactionAmount(Element tx) {
        BigDecimal amount = amount(path(tx, "AmtDtls", "TxAmt", "Amt"));
        return amount != null ? amount : amount(child(tx, "Amt"));
    }

    private static String description(Element tx, String entryInfo) {
        Element remittance = child(tx, "RmtInf");
        List<String> parts = new ArrayList<>();
        for (Element unstructured : children(remittance, "Ustrd")) {
            String value = text(unstructured);
            if (value != null) {
                parts.add(value);
            }
        }
        if (parts.isEmpty()) {
            String reference = firstText(child(remittance, "Strd"), "Ref");
            if (reference != null) {
                parts.add(reference);
            }
        }
        if (parts.isEmpty()) {
            String info = text(child(tx, "AddtlTxInf"));
            if (info != null) {
                parts.add(info);
            }
        }
        if (parts.isEmpty() && entryInfo != null) {
            parts.add(entryInfo);
        }
        return parts.isEmpty() ? null : String.join(" ", parts);
    }

    /**
     * Geeft de bank geen kenmerk, dan maken we er een van de inhoud. Twee gelijke regels in hetzelfde bestand krijgen
     * een volgnummer, zodat ze allebei worden ingelezen; hetzelfde bestand nog eens inlezen geeft dezelfde kenmerken.
     */
    private static String derivedReference(String accountIban, LocalDate date, BigDecimal amount, String endToEndId,
                                           String counterpartyIban, String description, Map<String, Integer> seen) {
        String content = String.join("|", accountIban, date.toString(), amount.toPlainString(),
                Objects.toString(endToEndId, ""), Objects.toString(counterpartyIban, ""),
                Objects.toString(description, ""));
        int occurrence = seen.merge(content, 1, Integer::sum);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((content + "|" + occurrence).getBytes(StandardCharsets.UTF_8));
            return "RDS-" + HexFormat.of().formatHex(hash, 0, 24);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 ontbreekt", e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // XML
    // ---------------------------------------------------------------------------------------------------------------

    private static Document parse(byte[] content) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new ByteArrayInputStream(content));
        } catch (SAXException | IOException e) {
            throw new IllegalArgumentException("Dit is geen bankafschrift in camt.053-formaat");
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("XML-parser kan niet veilig worden ingesteld", e);
        }
    }

    private static BigDecimal amount(Element element) {
        String value = text(element);
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Ongeldig bedrag in het afschrift: " + value);
        }
    }

    /** {@code <BookgDt><Dt>} of {@code <BookgDt><DtTm>}. */
    private static LocalDate date(Element element) {
        String value = text(child(element, "Dt"));
        if (value == null) {
            value = text(child(element, "DtTm"));
        }
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value.length() > 10 ? value.substring(0, 10) : value);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Ongeldige datum in het afschrift: " + value);
        }
    }

    private static Element child(Element parent, String localName) {
        if (parent == null) {
            return null;
        }
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && localName.equals(element.getLocalName())) {
                return element;
            }
        }
        return null;
    }

    private static List<Element> children(Element parent, String localName) {
        List<Element> result = new ArrayList<>();
        if (parent == null) {
            return result;
        }
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && localName.equals(element.getLocalName())) {
                result.add(element);
            }
        }
        return result;
    }

    private static List<Element> descendants(Element parent, String localName) {
        List<Element> result = new ArrayList<>();
        NodeList all = parent.getElementsByTagNameNS("*", localName);
        for (int i = 0; i < all.getLength(); i++) {
            result.add((Element) all.item(i));
        }
        return result;
    }

    private static Element path(Element start, String... names) {
        Element current = start;
        for (String name : names) {
            current = child(current, name);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /** De tekst van het eerste element met deze naam onder {@code parent} (op elke diepte). */
    private static String firstText(Element parent, String localName) {
        if (parent == null) {
            return null;
        }
        List<Element> found = descendants(parent, localName);
        return found.isEmpty() ? null : text(found.get(0));
    }

    private static String text(Element element) {
        if (element == null) {
            return null;
        }
        String value = element.getTextContent();
        if (value == null) {
            return null;
        }
        String clean = value.strip().replaceAll("\\s+", " ");
        return clean.isEmpty() ? null : clean;
    }

    private static String cut(String value, int length) {
        return value == null || value.length() <= length ? value : value.substring(0, length);
    }
}
