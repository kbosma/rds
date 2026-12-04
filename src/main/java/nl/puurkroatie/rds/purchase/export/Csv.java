package nl.puurkroatie.rds.purchase.export;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Een CSV-bestand zoals een Nederlandse spreadsheet het direct opent: puntkomma als scheidingsteken, komma in bedragen,
 * datums als jjjj-mm-dd en UTF-8 met BOM. Waarden met een scheidingsteken, aanhalingsteken of regeleinde komen tussen
 * aanhalingstekens. Een waarde die met =, +, - of @ begint krijgt een apostrof, zodat een spreadsheet er geen formule
 * van maakt (CSV-injectie); bedragen niet, die zijn altijd getallen.
 */
public final class Csv {

    private static final char SEPARATOR = ';';
    private static final String BOM = "﻿";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final StringBuilder text = new StringBuilder(BOM);

    public Csv(String... header) {
        row((Object[]) header);
    }

    public Csv row(Object... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                text.append(SEPARATOR);
            }
            text.append(format(values[i]));
        }
        text.append("\r\n");
        return this;
    }

    public byte[] bytes() {
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String format(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal amount) {
            return amount.setScale(Math.max(2, amount.scale()), java.math.RoundingMode.UNNECESSARY)
                    .toPlainString().replace('.', ',');
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.format(DATE_TIME);
        }
        if (value instanceof LocalDate date) {
            return date.format(DATE);
        }
        if (value instanceof Boolean flag) {
            return flag ? "ja" : "nee";
        }
        if (value instanceof List<?> list) {
            return quote(String.join(", ", list.stream().map(String::valueOf).toList()));
        }
        return quote(String.valueOf(value));
    }

    private static String quote(String value) {
        String safe = !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        if (safe.indexOf(SEPARATOR) >= 0 || safe.indexOf('"') >= 0 || safe.indexOf('\n') >= 0 || safe.indexOf('\r') >= 0) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }
}
