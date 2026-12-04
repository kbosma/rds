package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.BankStatementResultDto;
import nl.puurkroatie.rds.purchase.dto.BankTransactionDto;
import nl.puurkroatie.rds.purchase.dto.BankTransactionLinkDto;
import nl.puurkroatie.rds.purchase.dto.LinkableInstallmentDto;

import java.util.List;
import java.util.UUID;

/** Afletteren met het bankafschrift (§9): camt.053 inlezen, automatisch koppelen en de lijst "nog te koppelen". */
public interface BankStatementService {

    BankStatementResultDto upload(String fileName, byte[] content);

    /** Nog te koppelen afschrijvingen, met voorstellen; met {@code includeIgnored} ook wat niet bij het reisdossier hoort. */
    List<BankTransactionDto> open(boolean includeIgnored);

    /** De laatst gekoppelde of genegeerde regels. */
    List<BankTransactionDto> handled();

    long countOpen();

    /** Termijnen van een leverancier waaraan deze afschrijving gekoppeld kan worden. */
    List<LinkableInstallmentDto> linkable(UUID bankTransactionId, UUID supplierId);

    BankTransactionDto link(UUID bankTransactionId, BankTransactionLinkDto dto);

    BankTransactionDto unlink(UUID bankTransactionId);

    BankTransactionDto ignore(UUID bankTransactionId, boolean ignored);
}
