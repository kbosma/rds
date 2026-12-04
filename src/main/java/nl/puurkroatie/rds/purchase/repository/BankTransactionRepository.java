package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.BankTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, UUID> {

    /** Sleutel tegen dubbel inlezen: het kenmerk van de bank is uniek per rekening. */
    static String key(String accountIban, String bankReference) {
        return accountIban + "|" + bankReference;
    }

    /** Welke van deze bankkenmerken al zijn ingelezen, als {@link #key(String, String)} (tegen dubbel inlezen). */
    @Query("SELECT CONCAT(t.accountIban, '|', t.bankReference) FROM BankTransaction t "
            + "WHERE t.tenantOrganization = :organizationId AND t.bankReference IN :references")
    List<String> findExistingReferences(UUID organizationId, Collection<String> references);

    /** Nog te koppelen, of (met {@code includeIgnored}) ook de regels die niet bij het reisdossier horen. */
    @Query("SELECT t FROM BankTransaction t WHERE t.tenantOrganization = :organizationId AND t.matchType IS NULL "
            + "AND (:includeIgnored = true OR t.ignored = false) ORDER BY t.bookingDate DESC, t.createdAt DESC")
    List<BankTransaction> findOpen(UUID organizationId, boolean includeIgnored);

    /** De laatst ingelezen regels, gekoppeld of niet, met hun betaling. */
    @Query("SELECT t FROM BankTransaction t LEFT JOIN FETCH t.supplierPayment p LEFT JOIN FETCH p.supplier "
            + "WHERE t.tenantOrganization = :organizationId AND (t.matchType IS NOT NULL OR t.ignored = true) "
            + "ORDER BY t.bookingDate DESC, t.createdAt DESC LIMIT 200")
    List<BankTransaction> findRecentHandled(UUID organizationId);

    @Query("SELECT t FROM BankTransaction t WHERE t.supplierPayment.supplierPaymentId IN :paymentIds")
    List<BankTransaction> findBySupplierPaymentIds(Collection<UUID> paymentIds);

    @Query("SELECT COUNT(t) FROM BankTransaction t WHERE t.tenantOrganization = :organizationId AND t.matchType IS NULL "
            + "AND t.ignored = false")
    long countOpen(UUID organizationId);
}
