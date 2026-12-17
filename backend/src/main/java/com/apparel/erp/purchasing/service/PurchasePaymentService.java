package com.apparel.erp.purchasing.service;

import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.common.sequence.DocumentSequenceType;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.purchasing.domain.PaymentMethod;
import com.apparel.erp.purchasing.domain.PurchaseOrder;
import com.apparel.erp.purchasing.domain.PurchaseOrderStatus;
import com.apparel.erp.purchasing.domain.PurchasePayment;
import com.apparel.erp.purchasing.domain.PurchasePaymentStatus;
import com.apparel.erp.purchasing.domain.PurchasePaymentView;
import com.apparel.erp.purchasing.dto.CreatePurchasePaymentRequest;
import com.apparel.erp.purchasing.dto.PurchasePaymentResponse;
import com.apparel.erp.purchasing.dto.ReconcilePurchasePaymentRequest;
import com.apparel.erp.purchasing.mapper.PurchaseOrderMapper;
import com.apparel.erp.purchasing.mapper.PurchasePaymentMapper;
import com.apparel.erp.purchasing.mapper.SupplierCreditLedgerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PurchasePaymentService {

    private final PurchaseOrderMapper purchaseOrderMapper;
    private final PurchasePaymentMapper purchasePaymentMapper;
    private final SupplierCreditLedgerMapper supplierCreditLedgerMapper;
    private final DocumentNumberGenerator documentNumberGenerator;

    @Transactional(rollbackFor = Exception.class)
    public PurchasePaymentResponse createPayment(
            Long poId, CreatePurchasePaymentRequest request, Long operatorId) {
        // Layer 2: lock purchase_orders first to serialize concurrent payments and prevent overpayment
        PurchaseOrder lockedPo = purchaseOrderMapper.selectByIdForUpdate(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        if (!PurchaseOrderStatus.POSTED.name().equals(lockedPo.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "PURCHASE_ORDER_NOT_POSTED",
                    "進貨單非已過帳（POSTED）狀態，無法建立付款紀錄：" + lockedPo.getPoNo());
        }

        BigDecimal paymentAmount = request.amount().setScale(
                InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        if (paymentAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_AMOUNT",
                    "付款金額必須大於 0");
        }

        BigDecimal activePaid = purchasePaymentMapper.sumActiveAmountByPurchaseOrderId(poId);
        BigDecimal netCreditOffset = supplierCreditLedgerMapper.sumPurchaseOrderOffsetNet(poId).negate()
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        BigDecimal remainingPayable = lockedPo.getTotalAmount().subtract(activePaid).subtract(netCreditOffset)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

        if (activePaid.add(netCreditOffset).add(paymentAmount).compareTo(lockedPo.getTotalAmount()) > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("poTotalAmount", lockedPo.getTotalAmount());
            details.put("activePaidAmount", activePaid);
            details.put("netCreditOffsetAmount", netCreditOffset);
            details.put("remainingPayableAmount", remainingPayable);
            details.put("requestedAmount", paymentAmount);
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "PURCHASE_PAYMENT_EXCEEDS_PAYABLE",
                    "付款金額超過進貨單剩餘應付餘額（嚴禁超付）。", details);
        }

        String paymentNo = documentNumberGenerator.next(DocumentSequenceType.PAY);
        Instant now = Instant.now();
        Instant paidAt = request.paidAt() != null ? request.paidAt().toInstant() : now;

        PurchasePayment payment = new PurchasePayment();
        payment.setPaymentNo(paymentNo);
        payment.setPurchaseOrderId(poId);
        payment.setSupplierId(lockedPo.getSupplierId());
        payment.setPaymentMethod(request.paymentMethod().name());
        payment.setAmount(paymentAmount);
        if (request.paymentMethod() == PaymentMethod.CASH) {
            payment.setStatus(PurchasePaymentStatus.RECONCILED.name());
            payment.setReconciledAt(now);
        } else {
            payment.setStatus(PurchasePaymentStatus.PENDING_CONFIRMATION.name());
            payment.setReconciledAt(null);
        }
        payment.setPaidAt(paidAt);
        payment.setVoidedAt(null);
        payment.setNote(trimToNull(request.note()));
        payment.setCreatedBy(operatorId);
        purchasePaymentMapper.insert(payment);

        PurchasePaymentView saved = purchasePaymentMapper.findViewById(payment.getId()).orElseThrow();
        return toResponse(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchasePaymentResponse reconcilePayment(
            Long paymentId, ReconcilePurchasePaymentRequest request) {
        // Layer 2: lock purchase_payments first to prevent concurrent double-reconciliation
        PurchasePayment lockedPayment = purchasePaymentMapper.selectByIdForUpdate(paymentId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_PAYMENT_NOT_FOUND",
                        "找不到指定的付款紀錄：" + paymentId));

        if (!PurchasePaymentStatus.PENDING_CONFIRMATION.name().equals(lockedPayment.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_PAYMENT_STATUS_TRANSITION",
                    "僅待確認入帳（PENDING_CONFIRMATION）狀態之付款紀錄可執行核銷，目前狀態：" + lockedPayment.getStatus());
        }

        Instant reconciledAt = (request != null && request.reconciledAt() != null)
                ? request.reconciledAt().toInstant()
                : Instant.now();
        purchasePaymentMapper.markReconciled(paymentId, reconciledAt);

        PurchasePaymentView updated = purchasePaymentMapper.findViewById(paymentId).orElseThrow();
        return toResponse(updated);
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchasePaymentResponse voidPayment(Long paymentId) {
        // Layer 2: lock purchase_payments first to prevent concurrent double-void
        PurchasePayment lockedPayment = purchasePaymentMapper.selectByIdForUpdate(paymentId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_PAYMENT_NOT_FOUND",
                        "找不到指定的付款紀錄：" + paymentId));

        if (PurchasePaymentStatus.VOIDED.name().equals(lockedPayment.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_VOIDED",
                    "付款紀錄已作廢，無法重複作廢：" + lockedPayment.getPaymentNo());
        }

        purchasePaymentMapper.markVoided(paymentId, Instant.now());
        PurchasePaymentView updated = purchasePaymentMapper.findViewById(paymentId).orElseThrow();
        return toResponse(updated);
    }

    private PurchasePaymentResponse toResponse(PurchasePaymentView v) {
        return new PurchasePaymentResponse(
                v.getId(),
                v.getPaymentNo(),
                v.getPurchaseOrderId(),
                v.getPoNo(),
                v.getSupplierId(),
                v.getSupplierName(),
                v.getPaymentMethod(),
                v.getAmount(),
                v.getStatus(),
                v.getPaidAt(),
                v.getReconciledAt(),
                v.getVoidedAt(),
                v.getNote(),
                v.getCreatedBy(),
                v.getCreatedByName(),
                v.getCreatedAt(),
                v.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
