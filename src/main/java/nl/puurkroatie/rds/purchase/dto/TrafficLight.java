package nl.puurkroatie.rds.purchase.dto;

import com.fasterxml.jackson.annotation.JsonValue;

/** Stoplicht in het controle-overzicht (§12.1). */
public enum TrafficLight {

    GREEN, ORANGE, RED;

    @JsonValue
    public String toValue() {
        return name().toLowerCase();
    }

    /** De ernstigste van twee (rood &gt; oranje &gt; groen); {@code null} telt niet mee. */
    public static TrafficLight worst(TrafficLight a, TrafficLight b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
