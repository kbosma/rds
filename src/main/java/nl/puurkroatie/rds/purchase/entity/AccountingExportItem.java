package nl.puurkroatie.rds.purchase.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Welk onderdeel (factuur, betaling, reis, ontvangst, prijswijziging) in welke export zat, en in welke versie. Is het
 * onderdeel daarna gewijzigd, dan gaat het in de volgende export mee als correctie (§13.4).
 */
@Entity
@Table(name = "accounting_export_item")
public class AccountingExportItem {

    @EmbeddedId
    private AccountingExportItemId id;

    @Column(name = "item_version", nullable = false)
    private LocalDateTime itemVersion;

    @Column(name = "correction", nullable = false)
    private boolean correction;

    /** De betaling is na een eerdere export teruggeboekt of losgekoppeld: de boekhouding moet haar terugdraaien. */
    @Column(name = "withdrawn", nullable = false)
    private boolean withdrawn;

    protected AccountingExportItem() {
    }

    public AccountingExportItem(AccountingExportItemId id, LocalDateTime itemVersion, boolean correction,
                                boolean withdrawn) {
        this.id = id;
        this.itemVersion = itemVersion;
        this.correction = correction;
        this.withdrawn = withdrawn;
    }

    public AccountingExportItemId getId() {
        return id;
    }

    public LocalDateTime getItemVersion() {
        return itemVersion;
    }

    public boolean isCorrection() {
        return correction;
    }

    public boolean isWithdrawn() {
        return withdrawn;
    }
}
