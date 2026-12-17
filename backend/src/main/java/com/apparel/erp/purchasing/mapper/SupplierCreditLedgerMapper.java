package com.apparel.erp.purchasing.mapper;

import com.apparel.erp.purchasing.domain.SupplierCreditLedger;
import com.apparel.erp.purchasing.domain.SupplierCreditLedgerView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Strictly Append-Only mapper for dbo.supplier_credit_ledger.
 * UPDATE and DELETE are permanently forbidden.
 * Callers MUST lock dbo.suppliers via SupplierMapper.selectByIdForUpdate before mutating.
 */
@Mapper
public interface SupplierCreditLedgerMapper {

    int insert(SupplierCreditLedger entry);

    Optional<SupplierCreditLedgerView> findViewById(@Param("id") Long id);

    /**
     * Reads latest balance_after for a supplier in O(1) via IX_scl_supplier_id_id.
     * Caller MUST hold UPDLOCK on suppliers row when used for balance validation.
     */
    BigDecimal findLatestBalanceBySupplierId(@Param("supplierId") Long supplierId);

    /**
     * Sums PURCHASE_OFFSET (-) and VOID_REVERSAL (+) entries for a specific purchase order.
     * Returns <= 0.00 (0.00 means no remaining net credit offset on this PO).
     */
    BigDecimal sumPurchaseOrderOffsetNet(@Param("purchaseOrderId") Long purchaseOrderId);

    List<SupplierCreditLedgerView> selectViewsByPurchaseOrderId(@Param("purchaseOrderId") Long purchaseOrderId);

    long countBySupplierId(
            @Param("supplierId") Long supplierId,
            @Param("entryType") String entryType
    );

    List<SupplierCreditLedgerView> selectPageBySupplierId(
            @Param("supplierId") Long supplierId,
            @Param("entryType") String entryType,
            @Param("offset") int offset,
            @Param("size") int size
    );
}
