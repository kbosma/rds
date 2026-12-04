package nl.puurkroatie.rds.purchase.repository;

import nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PurchaseInvoiceLineRepository extends JpaRepository<PurchaseInvoiceLine, UUID> {

    @Query("SELECT l FROM PurchaseInvoiceLine l LEFT JOIN FETCH l.bookingCost c LEFT JOIN FETCH c.booking "
            + "WHERE l.purchaseInvoice.purchaseInvoiceId = :invoiceId ORDER BY l.sequence")
    List<PurchaseInvoiceLine> findByInvoiceId(UUID invoiceId);

    /** Geen factuur uitsluiten: een id dat nooit bestaat. */
    UUID NONE = new UUID(0L, 0L);

    /**
     * Regels van andere, niet-afgekeurde facturen voor deze inkoopposten (wat al gefactureerd is of wordt).
     * Geen factuur uitsluiten: {@link #NONE}.
     */
    @Query("SELECT l FROM PurchaseInvoiceLine l JOIN FETCH l.purchaseInvoice i "
            + "WHERE l.bookingCost.bookingCostId IN :bookingCostIds "
            + "AND i.status <> nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus.REJECTED "
            + "AND i.purchaseInvoiceId <> :exceptInvoiceId")
    List<PurchaseInvoiceLine> findOtherLinesForCosts(Collection<UUID> bookingCostIds, UUID exceptInvoiceId);

    @Query("SELECT COUNT(l) > 0 FROM PurchaseInvoiceLine l WHERE l.bookingCost.bookingCostId = :bookingCostId")
    boolean existsForBookingCost(UUID bookingCostId);

    @Query("SELECT COUNT(l) > 0 FROM PurchaseInvoiceLine l WHERE l.bookingCost.bookingCostId = :bookingCostId "
            + "AND l.purchaseInvoice.purchaseInvoiceId <> :exceptInvoiceId")
    boolean existsForBookingCostOnOtherInvoice(UUID bookingCostId, UUID exceptInvoiceId);

    /** Regels van goedgekeurde facturen van een organisatie, met factuur, leverancier, inkooppost en boeking. */
    @Query("SELECT l FROM PurchaseInvoiceLine l JOIN FETCH l.purchaseInvoice i JOIN FETCH i.supplier "
            + "LEFT JOIN FETCH l.bookingCost c LEFT JOIN FETCH c.booking "
            + "WHERE i.tenantOrganization = :organizationId "
            + "AND i.status = nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus.APPROVED "
            + "ORDER BY i.invoiceDate, i.invoiceNumber, l.sequence")
    List<PurchaseInvoiceLine> findApprovedLines(UUID organizationId);

    /** Regels van goedgekeurde facturen voor deze inkoopposten (wat gefactureerd is, §12.2). */
    @Query("SELECT l FROM PurchaseInvoiceLine l JOIN FETCH l.purchaseInvoice i "
            + "WHERE l.bookingCost.bookingCostId IN :bookingCostIds "
            + "AND i.status = nl.puurkroatie.rds.purchase.entity.PurchaseInvoiceStatus.APPROVED")
    List<PurchaseInvoiceLine> findApprovedForCosts(Collection<UUID> bookingCostIds);
}
