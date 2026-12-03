package nl.puurkroatie.rds.purchase.service;

import nl.puurkroatie.rds.purchase.dto.SupplierPaymentRuleDto;

import java.util.List;
import java.util.UUID;

/** Het betaalschema van een leverancier (§5.1). Leeg = de vaste regel: 100%, 30 dagen na factuurdatum (§5.2). */
public interface SupplierPaymentRuleService {

    List<SupplierPaymentRuleDto> findBySupplierId(UUID supplierId);

    /** Vervangt het hele schema. Geldt voor inkoopposten die daarna worden bevestigd; bestaande termijnen blijven. */
    List<SupplierPaymentRuleDto> replace(UUID supplierId, List<SupplierPaymentRuleDto> rules);
}
