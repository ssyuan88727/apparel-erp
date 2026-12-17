package com.apparel.erp.purchasing.mapper;

import com.apparel.erp.purchasing.domain.PurchasePayment;
import com.apparel.erp.purchasing.domain.PurchasePaymentView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Mapper
public interface PurchasePaymentMapper {

    int insert(PurchasePayment payment);

    /**
     * Pessimistic row lock on purchase_payments (Layer 2).
     */
    Optional<PurchasePayment> selectByIdForUpdate(@Param("id") Long id);

    Optional<PurchasePaymentView> findViewById(@Param("id") Long id);

    List<PurchasePaymentView> selectViewsByPurchaseOrderId(@Param("purchaseOrderId") Long purchaseOrderId);

    long countActiveByPurchaseOrderId(@Param("purchaseOrderId") Long purchaseOrderId);

    BigDecimal sumActiveAmountByPurchaseOrderId(@Param("purchaseOrderId") Long purchaseOrderId);

    int markReconciled(@Param("id") Long id, @Param("reconciledAt") Instant reconciledAt);

    int markVoided(@Param("id") Long id, @Param("voidedAt") Instant voidedAt);
}
