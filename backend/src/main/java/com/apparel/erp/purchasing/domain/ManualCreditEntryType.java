package com.apparel.erp.purchasing.domain;

/**
 * Restricted entry types allowed via POST /api/v1/suppliers/{supplierId}/credit-ledger/manual.
 */
public enum ManualCreditEntryType {
    OPENING_BALANCE,
    WITHDRAWAL_WRITEOFF
}
