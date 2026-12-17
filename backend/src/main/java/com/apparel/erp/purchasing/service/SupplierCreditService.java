package com.apparel.erp.purchasing.service;

import com.apparel.erp.catalog.domain.Supplier;
import com.apparel.erp.catalog.mapper.SupplierMapper;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.purchasing.domain.ManualCreditEntryType;
import com.apparel.erp.purchasing.domain.PurchaseOrder;
import com.apparel.erp.purchasing.domain.PurchaseOrderStatus;
import com.apparel.erp.purchasing.domain.SupplierCreditEntryType;
import com.apparel.erp.purchasing.domain.SupplierCreditLedger;
import com.apparel.erp.purchasing.domain.SupplierCreditLedgerView;
import com.apparel.erp.purchasing.domain.SupplierCreditReferenceType;
import com.apparel.erp.purchasing.dto.ManualSupplierCreditRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.ReversePurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerItemResponse;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerPageResponse;
import com.apparel.erp.purchasing.mapper.PurchaseOrderMapper;
import com.apparel.erp.purchasing.mapper.PurchasePaymentMapper;
import com.apparel.erp.purchasing.mapper.SupplierCreditLedgerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SupplierCreditService {

    private final SupplierMapper supplierMapper;
    private final PurchaseOrderMapper purchaseOrderMapper;
    private final PurchasePaymentMapper purchasePaymentMapper;
    private final SupplierCreditLedgerMapper supplierCreditLedgerMapper;

    public SupplierCreditLedgerPageResponse listSupplierCreditLedger(
            Long supplierId,
            SupplierCreditEntryType entryType,
            Integer page,
            Integer size) {
        Supplier supplier = supplierMapper.findById(supplierId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到指定的廠商：" + supplierId));

        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String entryTypeStr = entryType != null ? entryType.name() : null;

        BigDecimal currentBalance = supplierCreditLedgerMapper.findLatestBalanceBySupplierId(supplierId)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

        long total = supplierCreditLedgerMapper.countBySupplierId(supplierId, entryTypeStr);
        PageResponse<SupplierCreditLedgerItemResponse> ledgerPage;
        if (total == 0) {
            ledgerPage = PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        } else {
            int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
            List<SupplierCreditLedgerItemResponse> items = supplierCreditLedgerMapper
                    .selectPageBySupplierId(supplierId, entryTypeStr, offset, normalizedSize)
                    .stream()
                    .map(this::toItemResponse)
                    .toList();
            ledgerPage = PageResponse.of(items, normalizedPage, normalizedSize, total);
        }

        return new SupplierCreditLedgerPageResponse(
                supplier.getId(),
                supplier.getSupplierCode(),
                supplier.getName(),
                currentBalance,
                ledgerPage
        );
    }

    /**
     * Offsets a POSTED purchase order using supplier credit.
     * Strict lock order: Layer 1 (suppliers) -> Layer 2 (purchase_orders).
     */
    @Transactional(rollbackFor = Exception.class)
    public SupplierCreditLedgerItemResponse offsetPurchaseOrder(
            Long poId, PurchaseOrderCreditOffsetRequest request, Long operatorId) {
        // Unlocked read solely to get supplierId for Layer 1 lock
        PurchaseOrder initialPo = purchaseOrderMapper.findById(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        // Layer 1: lock suppliers
        supplierMapper.selectByIdForUpdate(initialPo.getSupplierId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到指定的廠商：" + initialPo.getSupplierId()));

        // Layer 2: lock purchase_orders
        PurchaseOrder lockedPo = purchaseOrderMapper.selectByIdForUpdate(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        if (!PurchaseOrderStatus.POSTED.name().equals(lockedPo.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "PURCHASE_ORDER_NOT_POSTED",
                    "進貨單非已過帳（POSTED）狀態，無法執行儲值金折抵：" + lockedPo.getPoNo());
        }

        BigDecimal offsetAmount = request.amount().setScale(
                InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        if (offsetAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_CREDIT_AMOUNT",
                    "儲值金折抵金額必須大於 0");
        }

        BigDecimal currentBalance = supplierCreditLedgerMapper
                .findLatestBalanceBySupplierId(lockedPo.getSupplierId())
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        if (offsetAmount.compareTo(currentBalance) > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("currentBalance", currentBalance);
            details.put("requestedAmount", offsetAmount);
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_SUPPLIER_CREDIT",
                    "廠商可用儲值金餘額不足，無法折抵（餘額不可為負數）。", details);
        }

        BigDecimal activePaid = purchasePaymentMapper.sumActiveAmountByPurchaseOrderId(poId);
        BigDecimal netCreditOffset = supplierCreditLedgerMapper.sumPurchaseOrderOffsetNet(poId).negate()
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        BigDecimal remainingPayable = lockedPo.getTotalAmount().subtract(activePaid).subtract(netCreditOffset)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

        if (offsetAmount.compareTo(remainingPayable) > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("poTotalAmount", lockedPo.getTotalAmount());
            details.put("activePaidAmount", activePaid);
            details.put("netCreditOffsetAmount", netCreditOffset);
            details.put("remainingPayableAmount", remainingPayable);
            details.put("requestedAmount", offsetAmount);
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "CREDIT_OFFSET_EXCEEDS_PAYABLE",
                    "儲值金折抵金額超過進貨單剩餘未付應付餘額。", details);
        }

        BigDecimal newBalance = currentBalance.subtract(offsetAmount)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

        SupplierCreditLedger entry = new SupplierCreditLedger();
        entry.setSupplierId(lockedPo.getSupplierId());
        entry.setEntryType(SupplierCreditEntryType.PURCHASE_OFFSET.name());
        entry.setReferenceType(SupplierCreditReferenceType.PURCHASE_ORDER.name());
        entry.setReferenceId(poId);
        entry.setAmount(offsetAmount.negate());
        entry.setBalanceAfter(newBalance);
        entry.setNote(trimToNull(request.note()) != null
                ? trimToNull(request.note())
                : "進貨單儲值金折抵 (" + lockedPo.getPoNo() + ")");
        entry.setCreatedBy(operatorId);
        supplierCreditLedgerMapper.insert(entry);

        SupplierCreditLedgerView saved = supplierCreditLedgerMapper.findViewById(entry.getId()).orElseThrow();
        return toItemResponse(saved);
    }

    /**
     * Reverses credit offset on a POSTED purchase order by appending a positive VOID_REVERSAL entry.
     * Strict lock order: Layer 1 (suppliers) -> Layer 2 (purchase_orders).
     */
    @Transactional(rollbackFor = Exception.class)
    public SupplierCreditLedgerItemResponse reversePurchaseOrderOffset(
            Long poId, ReversePurchaseOrderCreditOffsetRequest request, Long operatorId) {
        // Unlocked read solely to get supplierId for Layer 1 lock
        PurchaseOrder initialPo = purchaseOrderMapper.findById(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        // Layer 1: lock suppliers
        supplierMapper.selectByIdForUpdate(initialPo.getSupplierId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到指定的廠商：" + initialPo.getSupplierId()));

        // Layer 2: lock purchase_orders
        PurchaseOrder lockedPo = purchaseOrderMapper.selectByIdForUpdate(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        if (!PurchaseOrderStatus.POSTED.name().equals(lockedPo.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "PURCHASE_ORDER_NOT_POSTED",
                    "進貨單非已過帳（POSTED）狀態，無法執行儲值金折抵沖正：" + lockedPo.getPoNo());
        }

        BigDecimal netCreditOffset = supplierCreditLedgerMapper.sumPurchaseOrderOffsetNet(poId).negate()
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        if (netCreditOffset.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_CREDIT_OFFSET_TO_REVERSE",
                    "該進貨單目前無未沖正之儲值金折抵金額：" + lockedPo.getPoNo());
        }

        BigDecimal reverseAmount;
        if (request != null && request.amount() != null) {
            reverseAmount = request.amount().setScale(
                    InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
            if (reverseAmount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_CREDIT_AMOUNT",
                        "沖正金額必須大於 0");
            }
            if (reverseAmount.compareTo(netCreditOffset) > 0) {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("remainingOffsetAmount", netCreditOffset);
                details.put("requestedReverseAmount", reverseAmount);
                throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "REVERSE_AMOUNT_EXCEEDS_OFFSET",
                        "沖正金額不可超過該進貨單剩餘未沖正之儲值金折抵金額。", details);
            }
        } else {
            reverseAmount = netCreditOffset;
        }

        BigDecimal currentBalance = supplierCreditLedgerMapper
                .findLatestBalanceBySupplierId(lockedPo.getSupplierId())
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        BigDecimal newBalance = currentBalance.add(reverseAmount)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

        String note = request != null ? trimToNull(request.note()) : null;
        SupplierCreditLedger entry = new SupplierCreditLedger();
        entry.setSupplierId(lockedPo.getSupplierId());
        entry.setEntryType(SupplierCreditEntryType.VOID_REVERSAL.name());
        entry.setReferenceType(SupplierCreditReferenceType.PURCHASE_ORDER.name());
        entry.setReferenceId(poId);
        entry.setAmount(reverseAmount);
        entry.setBalanceAfter(newBalance);
        entry.setNote(note != null ? note : "進貨單儲值金折抵沖正 (" + lockedPo.getPoNo() + ")");
        entry.setCreatedBy(operatorId);
        supplierCreditLedgerMapper.insert(entry);

        SupplierCreditLedgerView saved = supplierCreditLedgerMapper.findViewById(entry.getId()).orElseThrow();
        return toItemResponse(saved);
    }

    /**
     * Records a manual OPENING_BALANCE (+) or WITHDRAWAL_WRITEOFF (-) ledger entry.
     * Strict lock: Layer 1 (suppliers). Enforces balance_after >= 0.
     */
    @Transactional(rollbackFor = Exception.class)
    public SupplierCreditLedgerItemResponse recordManualEntry(
            Long supplierId, ManualSupplierCreditRequest request, Long operatorId) {
        // Layer 1: lock suppliers before mutating supplier_credit_ledger
        supplierMapper.selectByIdForUpdate(supplierId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到指定的廠商：" + supplierId));

        BigDecimal magnitude = request.amount().setScale(
                InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        if (magnitude.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_CREDIT_AMOUNT",
                    "儲值金異動金額必須大於 0");
        }

        BigDecimal currentBalance = supplierCreditLedgerMapper.findLatestBalanceBySupplierId(supplierId)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

        BigDecimal signedAmount;
        BigDecimal newBalance;
        if (request.entryType() == ManualCreditEntryType.OPENING_BALANCE) {
            signedAmount = magnitude;
            newBalance = currentBalance.add(magnitude)
                    .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        } else {
            if (currentBalance.compareTo(magnitude) < 0) {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("currentBalance", currentBalance);
                details.put("requestedAmount", magnitude);
                throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_SUPPLIER_CREDIT",
                        "廠商儲值金餘額不足，提領/呆帳沖銷後餘額不可為負數。", details);
            }
            signedAmount = magnitude.negate();
            newBalance = currentBalance.subtract(magnitude)
                    .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        }

        SupplierCreditLedger entry = new SupplierCreditLedger();
        entry.setSupplierId(supplierId);
        entry.setEntryType(request.entryType().name());
        entry.setReferenceType(SupplierCreditReferenceType.MANUAL.name());
        entry.setReferenceId(null);
        entry.setAmount(signedAmount);
        entry.setBalanceAfter(newBalance);
        entry.setNote(trimToNull(request.note()));
        entry.setCreatedBy(operatorId);
        supplierCreditLedgerMapper.insert(entry);

        SupplierCreditLedgerView saved = supplierCreditLedgerMapper.findViewById(entry.getId()).orElseThrow();
        return toItemResponse(saved);
    }

    private SupplierCreditLedgerItemResponse toItemResponse(SupplierCreditLedgerView v) {
        return new SupplierCreditLedgerItemResponse(
                v.getId(),
                v.getSupplierId(),
                v.getEntryType(),
                v.getReferenceType(),
                v.getReferenceId(),
                v.getReferenceNo(),
                v.getAmount(),
                v.getBalanceAfter(),
                v.getNote(),
                v.getCreatedBy(),
                v.getCreatedByName(),
                v.getCreatedAt()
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
