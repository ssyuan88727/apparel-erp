package com.apparel.erp.finance.service;

import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.common.sequence.DocumentSequenceType;
import com.apparel.erp.finance.domain.OperatingExpense;
import com.apparel.erp.finance.domain.OperatingExpenseType;
import com.apparel.erp.finance.domain.OperatingExpenseView;
import com.apparel.erp.finance.dto.CreateOperatingExpenseRequest;
import com.apparel.erp.finance.dto.OperatingExpenseResponse;
import com.apparel.erp.finance.mapper.OperatingExpenseMapper;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.purchasing.mapper.PurchaseOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OperatingExpenseService {

    private final OperatingExpenseMapper operatingExpenseMapper;
    private final PurchaseOrderMapper purchaseOrderMapper;
    private final DocumentNumberGenerator documentNumberGenerator;

    public PageResponse<OperatingExpenseResponse> listExpenses(
            OperatingExpenseType expenseType,
            Long purchaseOrderId,
            String keyword,
            LocalDate startDate,
            LocalDate endDate,
            Integer page,
            Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String expenseTypeStr = expenseType != null ? expenseType.name() : null;
        String trimmedKeyword = trimToNull(keyword);

        Instant startUtc = startDate != null
                ? startDate.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;
        Instant endUtc = endDate != null
                ? endDate.plusDays(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;

        long total = operatingExpenseMapper.countByCondition(
                expenseTypeStr, purchaseOrderId, trimmedKeyword, startUtc, endUtc);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<OperatingExpenseResponse> items = operatingExpenseMapper.selectPageByCondition(
                        expenseTypeStr, purchaseOrderId, trimmedKeyword, startUtc, endUtc, offset, normalizedSize)
                .stream()
                .map(this::toResponse)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    /**
     * Records shipping/packaging/misc costs as independent operating expenses.
     * Strictly never allocates costs into SKU avg_unit_cost (SPEC 3.3.2 & 6.2).
     */
    @Transactional(rollbackFor = Exception.class)
    public OperatingExpenseResponse createExpense(CreateOperatingExpenseRequest request, Long operatorId) {
        BigDecimal scaledAmount = request.amount().setScale(
                InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        if (scaledAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_EXPENSE_AMOUNT",
                    "營業費用金額必須大於 0");
        }

        if (request.purchaseOrderId() != null) {
            purchaseOrderMapper.findById(request.purchaseOrderId())
                    .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                            "找不到關聯的進貨單：" + request.purchaseOrderId()));
        }

        String expenseNo = documentNumberGenerator.next(DocumentSequenceType.EXP);
        Instant incurredAt = request.incurredAt() != null ? request.incurredAt().toInstant() : Instant.now();

        OperatingExpense expense = new OperatingExpense();
        expense.setExpenseNo(expenseNo);
        expense.setExpenseType(request.expenseType().name());
        expense.setPurchaseOrderId(request.purchaseOrderId());
        expense.setAmount(scaledAmount);
        expense.setIncurredAt(incurredAt);
        expense.setNote(trimToNull(request.note()));
        expense.setCreatedBy(operatorId);
        operatingExpenseMapper.insert(expense);

        OperatingExpenseView saved = operatingExpenseMapper.findViewById(expense.getId()).orElseThrow();
        return toResponse(saved);
    }

    private OperatingExpenseResponse toResponse(OperatingExpenseView v) {
        return new OperatingExpenseResponse(
                v.getId(),
                v.getExpenseNo(),
                v.getExpenseType(),
                v.getPurchaseOrderId(),
                v.getPoNo(),
                v.getAmount(),
                v.getIncurredAt(),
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
