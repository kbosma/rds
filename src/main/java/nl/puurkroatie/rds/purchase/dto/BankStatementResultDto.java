package nl.puurkroatie.rds.purchase.dto;

import java.util.List;

/**
 * Wat het inlezen van een bankafschrift opleverde (§9).
 *
 * @param lines            regels in het bestand
 * @param alreadyImported  regels die al eerder waren ingelezen (overgeslagen)
 * @param skipped          bijschrijvingen (ontvangsten via Mollie) en regels in een andere munt: niet bewaard
 * @param paid             overboekingen die via hun betaalkenmerk op betaald zijn gezet
 * @param confirmed        overboekingen die al (met de hand) op betaald stonden en nu door de bank zijn bevestigd
 * @param reversed         overboekingen die de bank heeft teruggeboekt: weer mislukt, termijnen weer vrij
 * @param toLink           afschrijvingen die een medewerker nog moet koppelen
 * @param reversedSuppliers leveranciers van de teruggeboekte overboekingen, voor de melding
 */
public record BankStatementResultDto(
        String fileName,
        List<String> accountIbans,
        int lines,
        int alreadyImported,
        int skipped,
        int paid,
        int confirmed,
        int reversed,
        int toLink,
        List<String> reversedSuppliers) {
}
