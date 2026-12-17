package com.apparel.erp.inventory.domain;

public enum InventoryChangeType {
    PURCHASE_IN,
    PURCHASE_VOID_OUT,
    PURCHASE_RETURN_OUT,
    ADJUSTMENT_SURPLUS,
    ADJUSTMENT_DEFICIT,
    ADJUSTMENT_SCRAP,
    SALES_RESERVE,
    SALES_UNRESERVE,
    SALES_SHIP_OUT,
    SALES_RETURN_GOOD_IN
}
