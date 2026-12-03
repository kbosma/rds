package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.common.ConflictException;

/**
 * De boeker heeft minder betaald dan de leveranciers na deze bevestiging zouden krijgen (§12.4). Een gewone
 * waarschuwing: opnieuw bevestigen met {@code acknowledgeCoverage=true} gaat door.
 */
public class CoverageWarningException extends ConflictException {

    public CoverageWarningException(String message) {
        super(message);
    }
}
