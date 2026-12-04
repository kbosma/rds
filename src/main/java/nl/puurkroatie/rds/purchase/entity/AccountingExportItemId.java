package nl.puurkroatie.rds.purchase.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class AccountingExportItemId implements Serializable {

    @Column(name = "accounting_export_id")
    private UUID accountingExportId;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type")
    private ExportItemType itemType;

    @Column(name = "item_id")
    private UUID itemId;

    protected AccountingExportItemId() {
    }

    public AccountingExportItemId(UUID accountingExportId, ExportItemType itemType, UUID itemId) {
        this.accountingExportId = accountingExportId;
        this.itemType = itemType;
        this.itemId = itemId;
    }

    public UUID getAccountingExportId() {
        return accountingExportId;
    }

    public ExportItemType getItemType() {
        return itemType;
    }

    public UUID getItemId() {
        return itemId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AccountingExportItemId other)) {
            return false;
        }
        return Objects.equals(accountingExportId, other.accountingExportId) && itemType == other.itemType
                && Objects.equals(itemId, other.itemId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(accountingExportId, itemType, itemId);
    }
}
