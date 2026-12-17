package com.apparel.erp.common.mapper;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DocumentSequenceMapper {

    long nextPoSeq();

    long nextPaymentSeq();

    long nextPurchaseReturnSeq();

    long nextAdjustmentSeq();

    long nextExpenseSeq();

    long nextSalesReturnSeq();
}
