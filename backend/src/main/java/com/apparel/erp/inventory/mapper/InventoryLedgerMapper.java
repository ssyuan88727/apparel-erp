package com.apparel.erp.inventory.mapper;

import com.apparel.erp.inventory.domain.InventoryLedger;
import com.apparel.erp.inventory.domain.InventoryLedgerView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * Strictly Append-Only mapper for dbo.inventory_ledger.
 * UPDATE and DELETE are permanently forbidden.
 */
@Mapper
public interface InventoryLedgerMapper {

    int insert(InventoryLedger ledger);

    long countBySkuId(@Param("skuId") Long skuId);

    List<InventoryLedgerView> selectPageBySkuId(
            @Param("skuId") Long skuId,
            @Param("offset") int offset,
            @Param("size") int size
    );
}
