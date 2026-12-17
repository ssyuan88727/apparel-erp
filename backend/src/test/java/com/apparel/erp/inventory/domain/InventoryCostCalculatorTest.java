package com.apparel.erp.inventory.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryCostCalculatorTest {

    private final InventoryCostCalculator calculator = new InventoryCostCalculator();

    @Nested
    @DisplayName("calculateWeightedAverageOnInbound")
    class WeightedAverageOnInboundTests {

        @Test
        @DisplayName("當 oldOnHand == 0 時，應歸零重置為本次入庫單價 (scale = 4)")
        void shouldResetAverageCostWhenOldOnHandIsZero() {
            BigDecimal result = calculator.calculateWeightedAverageOnInbound(
                    0,
                    new BigDecimal("999.9999"),
                    10,
                    new BigDecimal("250.5")
            );

            assertThat(result).isEqualByComparingTo("250.5000");
            assertThat(result.scale()).isEqualTo(4);
        }

        @Test
        @DisplayName("當 oldOnHand == 0 且 oldAvgCost 為 null 時，仍可正常重置為本次入庫單價")
        void shouldResetAverageCostWhenOldOnHandIsZeroAndOldAvgIsNull() {
            BigDecimal result = calculator.calculateWeightedAverageOnInbound(
                    0,
                    null,
                    5,
                    new BigDecimal("120.12345")
            );

            assertThat(result).isEqualByComparingTo("120.1235");
            assertThat(result.scale()).isEqualTo(4);
        }

        @Test
        @DisplayName("當 oldOnHand > 0 時，應以移動加權平均計算並採 HALF_UP 進位至 4 位小數")
        void shouldCalculateMovingWeightedAverageWithHalfUpScale4() {
            // (1 * 100.0000 + 1 * 100.0001) / 2 = 100.00005 -> HALF_UP = 100.0001
            BigDecimal halfUpBoundary = calculator.calculateWeightedAverageOnInbound(
                    1,
                    new BigDecimal("100.0000"),
                    1,
                    new BigDecimal("100.0001")
            );
            assertThat(halfUpBoundary).isEqualByComparingTo("100.0001");
            assertThat(halfUpBoundary.scale()).isEqualTo(4);

            // (10 * 200.0000 + 20 * 230.0000) / 30 = 6600 / 30 = 220.0000
            BigDecimal exact = calculator.calculateWeightedAverageOnInbound(
                    10,
                    new BigDecimal("200.0000"),
                    20,
                    new BigDecimal("230.0000")
            );
            assertThat(exact).isEqualByComparingTo("220.0000");

            // (3 * 150.2500 + 4 * 180.1234) / 7 = 1171.2436 / 7 = 167.320514... -> 167.3205
            BigDecimal roundedDown = calculator.calculateWeightedAverageOnInbound(
                    3,
                    new BigDecimal("150.2500"),
                    4,
                    new BigDecimal("180.1234")
            );
            assertThat(roundedDown).isEqualByComparingTo("167.3205");
        }

        @Test
        @DisplayName("非法輸入應拋出 IllegalArgumentException")
        void shouldRejectInvalidInputs() {
            assertThatThrownBy(() -> calculator.calculateWeightedAverageOnInbound(
                    -1, BigDecimal.ZERO, 5, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThatThrownBy(() -> calculator.calculateWeightedAverageOnInbound(
                    5, BigDecimal.TEN, 0, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThatThrownBy(() -> calculator.calculateWeightedAverageOnInbound(
                    5, BigDecimal.TEN, -2, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThatThrownBy(() -> calculator.calculateWeightedAverageOnInbound(
                    5, BigDecimal.TEN, 2, new BigDecimal("-0.01")))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThatThrownBy(() -> calculator.calculateWeightedAverageOnInbound(
                    5, null, 2, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThatThrownBy(() -> calculator.calculateWeightedAverageOnInbound(
                    5, new BigDecimal("-1"), 2, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThatThrownBy(() -> calculator.calculateWeightedAverageOnInbound(
                    0, BigDecimal.ZERO, 2, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("calculateTotalCost")
    class TotalCostTests {

        @Test
        @DisplayName("應正確計算總成本並四捨五入至小數第 2 位 (HALF_UP)")
        void shouldCalculateTotalCostWithScale2() {
            // 3 * 100.0050 = 300.0150 -> 300.02
            BigDecimal result = calculator.calculateTotalCost(3, new BigDecimal("100.0050"));
            assertThat(result).isEqualByComparingTo("300.02");
            assertThat(result.scale()).isEqualTo(2);
        }

        @Test
        @DisplayName("數量為負數或成本為負數/null 應拋出例外")
        void shouldRejectInvalidTotalCostInputs() {
            assertThatThrownBy(() -> calculator.calculateTotalCost(-1, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> calculator.calculateTotalCost(1, new BigDecimal("-1")))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> calculator.calculateTotalCost(1, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("calculateVariance (進貨退回 / 作廢價差)")
    class VarianceTests {

        @Test
        @DisplayName("實際金額高於扣減庫存成本時應產生正價差")
        void shouldCalculatePositiveVariance() {
            BigDecimal variance = calculator.calculateVariance(
                    new BigDecimal("1200.00"),
                    new BigDecimal("1150.345")
            );
            // 1200.00 - 1150.345 = 49.655 -> 49.66
            assertThat(variance).isEqualByComparingTo("49.66");
            assertThat(variance.scale()).isEqualTo(2);
        }

        @Test
        @DisplayName("實際金額低於扣減庫存成本時應產生負價差")
        void shouldCalculateNegativeVariance() {
            BigDecimal variance = calculator.calculateVariance(
                    new BigDecimal("900.00"),
                    new BigDecimal("1000.00")
            );
            assertThat(variance).isEqualByComparingTo("-100.00");
            assertThat(variance.scale()).isEqualTo(2);
        }

        @Test
        @DisplayName("非法輸入應拋出 IllegalArgumentException")
        void shouldRejectInvalidVarianceInputs() {
            assertThatThrownBy(() -> calculator.calculateVariance(null, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> calculator.calculateVariance(BigDecimal.TEN, null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> calculator.calculateVariance(new BigDecimal("-1"), BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("calculateGrossProfit (銷售單毛利計算)")
    class GrossProfitTests {

        @Test
        @DisplayName("應明確排除 buyer_shipping_fee 並扣除 seller_coin_cashback 與各項平台費用及 COGS")
        void shouldCalculateGrossProfitExcludingBuyerShippingAndDeductingCoinCashback() {
            SalesOrderFeeSnapshot fees = new SalesOrderFeeSnapshot(
                    new BigDecimal("1500.00"), // productTotalAmount
                    new BigDecimal("60.00"),   // buyerShippingFee (必須被排除，不可加入也不可扣除)
                    new BigDecimal("50.00"),   // sellerVoucher
                    new BigDecimal("30.00"),   // sellerCoinCashback (必須扣除)
                    new BigDecimal("75.00"),   // transactionFee
                    new BigDecimal("45.00"),   // serviceFee
                    new BigDecimal("30.00"),   // paymentProcessingFee
                    new BigDecimal("0.00")     // returnShippingFee
            );
            BigDecimal totalCogs = new BigDecimal("620.555");

            // 1500 - 50 - 30 - 75 - 45 - 30 - 0 - 620.555 = 649.445 -> HALF_UP = 649.45
            BigDecimal grossProfit = calculator.calculateGrossProfit(fees, totalCogs);
            assertThat(grossProfit).isEqualByComparingTo("649.45");
            assertThat(grossProfit.scale()).isEqualTo(2);
        }

        @Test
        @DisplayName("當退貨運費與成本高於商品總額時，毛利可為負數")
        void shouldAllowNegativeGrossProfit() {
            SalesOrderFeeSnapshot fees = new SalesOrderFeeSnapshot(
                    new BigDecimal("300.00"),
                    new BigDecimal("60.00"),
                    new BigDecimal("0.00"),
                    new BigDecimal("10.00"),
                    new BigDecimal("15.00"),
                    new BigDecimal("10.00"),
                    new BigDecimal("6.00"),
                    new BigDecimal("60.00")
            );
            BigDecimal totalCogs = new BigDecimal("250.00");

            // 300 - 0 - 10 - 15 - 10 - 6 - 60 - 250 = -51.00
            BigDecimal grossProfit = calculator.calculateGrossProfit(fees, totalCogs);
            assertThat(grossProfit).isEqualByComparingTo("-51.00");
        }

        @Test
        @DisplayName("費用或 COGS 為 null 或負數時應拋出 IllegalArgumentException")
        void shouldRejectInvalidGrossProfitInputs() {
            assertThatThrownBy(() -> calculator.calculateGrossProfit(null, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);

            SalesOrderFeeSnapshot validFees = new SalesOrderFeeSnapshot(
                    new BigDecimal("100.00"),
                    new BigDecimal("60.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO
            );
            assertThatThrownBy(() -> calculator.calculateGrossProfit(validFees, new BigDecimal("-1.00")))
                    .isInstanceOf(IllegalArgumentException.class);

            SalesOrderFeeSnapshot negativeCoinFees = new SalesOrderFeeSnapshot(
                    new BigDecimal("100.00"),
                    new BigDecimal("60.00"),
                    BigDecimal.ZERO,
                    new BigDecimal("-5.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO
            );
            assertThatThrownBy(() -> calculator.calculateGrossProfit(negativeCoinFees, BigDecimal.TEN))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
