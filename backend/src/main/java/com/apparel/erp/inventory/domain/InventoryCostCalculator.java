package com.apparel.erp.inventory.domain;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Stateless pure-function domain calculator for moving weighted average unit cost,
 * total cost, purchase return/void variance, and sales order gross profit.
 * All calculations use BigDecimal with RoundingMode.HALF_UP; float/double are strictly forbidden.
 */
@Component
public class InventoryCostCalculator {

    public static final int COST_SCALE = 4;
    public static final int MONEY_SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    public BigDecimal calculateWeightedAverageOnInbound(
            int oldOnHand,
            BigDecimal oldAvgCost,
            int inboundQty,
            BigDecimal inboundUnitCost) {
        if (oldOnHand < 0) {
            throw new IllegalArgumentException("oldOnHand must be >= 0, got: " + oldOnHand);
        }
        if (inboundQty <= 0) {
            throw new IllegalArgumentException("inboundQty must be > 0, got: " + inboundQty);
        }
        requireNonNegative(inboundUnitCost, "inboundUnitCost");

        if (oldOnHand == 0) {
            if (oldAvgCost != null && oldAvgCost.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("oldAvgCost must be >= 0");
            }
            return inboundUnitCost.setScale(COST_SCALE, ROUNDING);
        }

        requireNonNegative(oldAvgCost, "oldAvgCost");

        BigDecimal oldTotalValue = oldAvgCost.multiply(BigDecimal.valueOf(oldOnHand));
        BigDecimal inboundTotalValue = inboundUnitCost.multiply(BigDecimal.valueOf(inboundQty));
        BigDecimal totalQty = BigDecimal.valueOf((long) oldOnHand + inboundQty);

        return oldTotalValue.add(inboundTotalValue).divide(totalQty, COST_SCALE, ROUNDING);
    }

    public BigDecimal calculateTotalCost(int qty, BigDecimal unitCost) {
        if (qty < 0) {
            throw new IllegalArgumentException("qty must be >= 0, got: " + qty);
        }
        requireNonNegative(unitCost, "unitCost");
        return unitCost.multiply(BigDecimal.valueOf(qty)).setScale(MONEY_SCALE, ROUNDING);
    }

    public BigDecimal calculateVariance(BigDecimal actualAmount, BigDecimal deductedInventoryCost) {
        requireNonNegative(actualAmount, "actualAmount");
        requireNonNegative(deductedInventoryCost, "deductedInventoryCost");
        return actualAmount.subtract(deductedInventoryCost).setScale(MONEY_SCALE, ROUNDING);
    }

    public BigDecimal calculateGrossProfit(SalesOrderFeeSnapshot fees, BigDecimal totalCogs) {
        if (fees == null) {
            throw new IllegalArgumentException("fees must not be null");
        }
        requireNonNegative(fees.productTotalAmount(), "productTotalAmount");
        requireNonNegative(fees.buyerShippingFee(), "buyerShippingFee");
        requireNonNegative(fees.sellerVoucher(), "sellerVoucher");
        requireNonNegative(fees.sellerCoinCashback(), "sellerCoinCashback");
        requireNonNegative(fees.transactionFee(), "transactionFee");
        requireNonNegative(fees.serviceFee(), "serviceFee");
        requireNonNegative(fees.paymentProcessingFee(), "paymentProcessingFee");
        requireNonNegative(fees.returnShippingFee(), "returnShippingFee");
        requireNonNegative(totalCogs, "totalCogs");

        // buyerShippingFee is explicitly excluded from gross profit
        return fees.productTotalAmount()
                .subtract(fees.sellerVoucher())
                .subtract(fees.sellerCoinCashback())
                .subtract(fees.transactionFee())
                .subtract(fees.serviceFee())
                .subtract(fees.paymentProcessingFee())
                .subtract(fees.returnShippingFee())
                .subtract(totalCogs)
                .setScale(MONEY_SCALE, ROUNDING);
    }

    private void requireNonNegative(BigDecimal value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException(fieldName + " must not be null");
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(fieldName + " must be >= 0, got: " + value);
        }
    }
}
