package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.BookingCostCreateDto;
import nl.puurkroatie.rds.purchase.dto.BookingCostDto;
import nl.puurkroatie.rds.purchase.dto.BookingCostUpdateDto;
import nl.puurkroatie.rds.purchase.dto.CoverageCheckDto;

import java.util.List;
import java.util.UUID;

/** Inkoopposten (docs/voorstel-leveranciersbetalingen.md, §3–§5, §8, §10). */
public interface BookingCostService {

    /** De inkoopposten van een boeking, met termijnen en betalingen. 404 als de boeking niet bestaat of van een andere organisatie is. */
    List<BookingCostDto> findByBookingId(UUID bookingId);

    BookingCostDto findById(UUID id);

    /**
     * Maakt een inkooppost. Op rekening: geschat, nog zonder termijnen (bevestigen maakt ze). Direct gekocht: meteen
     * bevestigd, met één termijn van 100% dat meteen betaald is (§8). Geen inkoop: bevestigd, € 0, zonder termijnen.
     */
    BookingCostDto create(BookingCostCreateDto dto);

    /**
     * Wijzigt omschrijving, soort, leverancier, referentie en inkoopprijs. Een andere prijs komt in het logboek; bij een
     * bevestigde post verandert alleen wat nog open staat, en anders komt er een extra termijn of een tegoed (§10).
     */
    BookingCostDto update(UUID id, BookingCostUpdateDto dto);

    /** Verwijdert een inkooppost. Kan niet als er al iets op betaald is: dat is geschiedenis. */
    void delete(UUID id);

    /** De dekking als je deze post nu zou bevestigen (§12.4). */
    CoverageCheckDto coverageCheck(UUID id);

    /**
     * Bevestigt een post op rekening en maakt de termijnen uit het betaalschema van de leverancier (of de vaste regel).
     * Geeft een waarschuwing (409) als de boeker te weinig heeft betaald, tenzij {@code acknowledgeCoverage}; dan legt
     * RDS vast wie doorging en wanneer.
     */
    BookingCostDto confirm(UUID id, boolean acknowledgeCoverage);
}
