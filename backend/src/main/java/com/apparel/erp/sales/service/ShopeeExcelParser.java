package com.apparel.erp.sales.service;

import com.apparel.erp.catalog.domain.ShopeeSkuMapping;
import com.apparel.erp.catalog.mapper.ShopeeSkuMappingMapper;
import com.apparel.erp.common.exception.BatchImportValidationException;
import com.apparel.erp.common.exception.BatchImportValidationException.UnboundMappingError;
import com.apparel.erp.common.exception.BatchImportValidationException.UnknownStatusError;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.sales.domain.ExcelColumnMapping;
import com.apparel.erp.sales.domain.ExcelSystemField;
import com.apparel.erp.sales.domain.SalesOrderStatus;
import com.apparel.erp.sales.dto.ShopeeImportSummaryResponse.ManualReviewOrder;
import com.apparel.erp.sales.mapper.ExcelColumnMappingMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Phase 1 of Shopee Excel two-phase import:
 * Pure in-memory parsing and pre-validation with NO database transaction and NO locks.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShopeeExcelParser {

    public static final String PHASE_1_UNKNOWN_STATUS = "PHASE_1_UNKNOWN_STATUS";
    public static final String PHASE_1_UNBOUND_SKU = "PHASE_1_UNBOUND_SKU";

    private static final String RAW_STATUS_UNPAID = "尚未付款";
    private static final String RAW_STATUS_TO_SHIP = "待出貨";
    private static final String RAW_STATUS_SHIPPING = "運送中";
    private static final String RAW_STATUS_COMPLETED = "已完成";
    private static final String RAW_STATUS_COMPLETED_IN_REVIEW = "已完成(鑑賞期內)";
    private static final String RAW_STATUS_CANCELLED = "不成立";

    private static final int BATCH_QUERY_CHUNK_SIZE = 500;
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(
            InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

    private static final List<DateTimeFormatter> TAIPEI_DATE_TIME_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-M-d H:m:s"),
            DateTimeFormatter.ofPattern("yyyy-M-d H:m"),
            DateTimeFormatter.ofPattern("yyyy/M/d H:m:s"),
            DateTimeFormatter.ofPattern("yyyy/M/d H:m"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME
    );

    private static final List<DateTimeFormatter> TAIPEI_DATE_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("yyyy/M/d")
    );

    private final ExcelColumnMappingMapper excelColumnMappingMapper;
    private final ShopeeSkuMappingMapper shopeeSkuMappingMapper;

    public ParsedShopeeImportBatch parseAndPreValidate(InputStream excelStream) {
        return parseAndPreValidate(excelStream, null);
    }

    public ParsedShopeeImportBatch parseAndPreValidate(InputStream excelStream, String password) {
        String normalizedPassword = (password == null || password.isBlank()) ? null : password;

        // 1. Load configured column mappings (non-transactional read)
        List<ExcelColumnMapping> mappings = excelColumnMappingMapper.selectAll();
        Map<ExcelSystemField, ExcelColumnMapping> mappingByField = new EnumMap<>(ExcelSystemField.class);
        for (ExcelColumnMapping m : mappings) {
            ExcelSystemField.fromKey(m.getSystemFieldKey()).ifPresent(f -> mappingByField.put(f, m));
        }

        List<String> unconfiguredRequired = new ArrayList<>();
        for (ExcelSystemField required : ExcelSystemField.requiredFields()) {
            ExcelColumnMapping m = mappingByField.get(required);
            if (m == null || m.getExcelHeaderName() == null || m.getExcelHeaderName().isBlank()) {
                unconfiguredRequired.add(required.name());
            }
        }
        if (!unconfiguredRequired.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INCOMPLETE_COLUMN_MAPPINGS",
                    "系統欄位標題對照設定不完整，請先設定所有必填欄位：" + String.join(", ", unconfiguredRequired),
                    unconfiguredRequired);
        }

        // 2. Parse workbook in memory
        Map<String, List<RawRowData>> rowsByOrderNo = new LinkedHashMap<>();
        try (Workbook workbook = WorkbookFactory.create(excelStream, normalizedPassword)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_EXCEL_FILE", "Excel 檔案不包含任何工作表");
            }
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "MISSING_EXCEL_COLUMNS", "Excel 檔案缺少標題列");
            }

            Map<String, Integer> headerIndexMap = readHeaderIndexMap(headerRow);
            Map<ExcelSystemField, Integer> colIdxByField = resolveAndValidateColumns(mappingByField, headerIndexMap);

            int lastRowNum = sheet.getLastRowNum();
            for (int r = 1; r <= lastRowNum; r++) {
                Row row = sheet.getRow(r);
                if (row == null || isRowCompletelyBlank(row)) {
                    continue;
                }
                int excelRowNumber = r + 1;
                RawRowData raw = extractRawRow(row, excelRowNumber, colIdxByField);
                rowsByOrderNo.computeIfAbsent(raw.platformOrderNo(), k -> new ArrayList<>()).add(raw);
            }
        } catch (BusinessException | BatchImportValidationException ex) {
            throw ex;
        } catch (EncryptedDocumentException ex) {
            log.warn("Encrypted Excel workbook could not be opened (passwordProvided={})", normalizedPassword != null);
            if (normalizedPassword == null) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "EXCEL_PASSWORD_REQUIRED",
                        "此報表檔案已加密，請輸入報表密碼後重新上傳");
            }
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "EXCEL_PASSWORD_INCORRECT",
                    "報表密碼錯誤，請確認密碼後重試");
        } catch (IOException | RuntimeException ex) {
            log.warn("Failed to parse uploaded .xlsx workbook", ex);
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EXCEL_FILE",
                    "無法讀取上傳的 .xlsx 檔案，請確認檔案格式正確");
        }

        if (rowsByOrderNo.isEmpty()) {
            return new ParsedShopeeImportBatch(List.of(), 0);
        }

        // 3. Validate all order statuses first; collect ALL unknown statuses before aborting
        List<UnknownStatusError> unknownStatusErrors = new ArrayList<>();
        Set<String> seenUnknownPairs = new HashSet<>();
        for (Map.Entry<String, List<RawRowData>> entry : rowsByOrderNo.entrySet()) {
            String orderNo = entry.getKey();
            for (RawRowData row : entry.getValue()) {
                if (mapRawStatus(row.rawStatus()) == RawShopeeStatus.UNKNOWN) {
                    String dedupKey = orderNo + "\u0000" + row.rawStatus();
                    if (seenUnknownPairs.add(dedupKey)) {
                        unknownStatusErrors.add(new UnknownStatusError(orderNo, row.rawStatus()));
                    }
                }
            }
        }
        if (!unknownStatusErrors.isEmpty()) {
            throw new BatchImportValidationException(
                    PHASE_1_UNKNOWN_STATUS,
                    "整批匯入已全數回滾（未寫入任何資料），發現無法辨識之蝦皮訂單狀態（UNKNOWN_ORDER_STATUS）。",
                    unknownStatusErrors,
                    List.of(),
                    List.of());
        }

        // 4. Filter out unpaid orders and aggregate items per order (merging duplicate shopee_item_model_code)
        int ignoredUnpaidOrders = 0;
        List<PreMappedOrder> preMappedOrders = new ArrayList<>();
        List<ManualReviewOrder> manualReviewOrders = new ArrayList<>();
        Map<String, UnboundCandidate> codeCandidates = new LinkedHashMap<>();

        for (Map.Entry<String, List<RawRowData>> entry : rowsByOrderNo.entrySet()) {
            String orderNo = entry.getKey();
            List<RawRowData> orderRows = entry.getValue();

            RawShopeeStatus groupStatus = mapRawStatus(orderRows.get(0).rawStatus());
            for (int i = 1; i < orderRows.size(); i++) {
                RawShopeeStatus rowStatus = mapRawStatus(orderRows.get(i).rawStatus());
                if (rowStatus != groupStatus) {
                    throw new BusinessException(
                            HttpStatus.BAD_REQUEST,
                            "CONFLICTING_ORDER_STATUS",
                            "同一筆訂單編號出現不一致的訂單狀態：" + orderNo);
                }
            }

            if (groupStatus == RawShopeeStatus.UNPAID) {
                ignoredUnpaidOrders++;
                continue;
            }

            RawRowData header = orderRows.get(0);
            List<AggregatedItem> aggregatedItems = aggregateItemsForOrder(orderNo, orderRows);
            for (AggregatedItem item : aggregatedItems) {
                codeCandidates.putIfAbsent(
                        item.shopeeItemModelCode(),
                        new UnboundCandidate(item.shopeeItemModelCode(), item.shopeeItemName(), item.shopeeModelName()));
            }

            boolean isCompletedInReview = orderRows.stream()
                    .anyMatch(r -> RAW_STATUS_COMPLETED_IN_REVIEW.equals(r.rawStatus().trim()));
            boolean hasReturnShippingFee = header.returnShippingFee().compareTo(BigDecimal.ZERO) > 0;
            int totalReturnedQty = aggregatedItems.stream()
                    .mapToInt(AggregatedItem::returnedQuantity)
                    .sum();
            if ((isCompletedInReview || hasReturnShippingFee) && totalReturnedQty == 0) {
                String reviewReason;
                if (isCompletedInReview && hasReturnShippingFee) {
                    reviewReason = "狀態為「已完成(鑑賞期內)」且含退貨運費，但退貨數量為 0，請人工核對退貨";
                } else if (isCompletedInReview) {
                    reviewReason = "狀態為「已完成(鑑賞期內)」且退貨數量為 0，請人工核對退貨";
                } else {
                    reviewReason = "含退貨運費但退貨數量為 0，請人工核對退貨";
                }
                manualReviewOrders.add(new ManualReviewOrder(orderNo, reviewReason));
            }

            preMappedOrders.add(new PreMappedOrder(
                    orderNo,
                    groupStatus.toSalesOrderStatus(),
                    header.orderCreatedAt(),
                    header.completedAt(),
                    header.productTotalAmount(),
                    header.buyerShippingFee(),
                    header.sellerVoucher(),
                    header.sellerCoinCashback(),
                    header.transactionFee(),
                    header.serviceFee(),
                    header.paymentProcessingFee(),
                    header.returnShippingFee(),
                    aggregatedItems
            ));
        }

        if (preMappedOrders.isEmpty()) {
            return new ParsedShopeeImportBatch(List.of(), ignoredUnpaidOrders, List.of());
        }

        // 5. Batch query active shopee_sku_mappings (is_active = 1) and block if ANY code is unbound
        List<String> allCodes = new ArrayList<>(codeCandidates.keySet());
        Map<String, ShopeeSkuMapping> activeMappingByCode = fetchActiveMappingsInChunks(allCodes);

        List<UnboundMappingError> unboundErrors = new ArrayList<>();
        for (Map.Entry<String, UnboundCandidate> entry : codeCandidates.entrySet()) {
            if (!activeMappingByCode.containsKey(entry.getKey())) {
                UnboundCandidate c = entry.getValue();
                unboundErrors.add(new UnboundMappingError(
                        c.shopeeItemModelCode(),
                        c.shopeeItemName(),
                        c.shopeeModelName()));
            }
        }
        if (!unboundErrors.isEmpty()) {
            throw new BatchImportValidationException(
                    PHASE_1_UNBOUND_SKU,
                    "整批匯入已全數回滾（未寫入任何資料），請先完成所有未綁定蝦皮商品編碼映射後再重新匯入。",
                    List.of(),
                    unboundErrors,
                    List.of());
        }

        // 6. Build resolved ParsedOrder list with skuId attached
        List<ParsedShopeeImportBatch.ParsedOrder> resolvedOrders = new ArrayList<>(preMappedOrders.size());
        for (PreMappedOrder order : preMappedOrders) {
            List<ParsedShopeeImportBatch.ParsedOrderItem> resolvedItems = order.items().stream()
                    .map(item -> {
                        ShopeeSkuMapping mapping = activeMappingByCode.get(item.shopeeItemModelCode());
                        return new ParsedShopeeImportBatch.ParsedOrderItem(
                                mapping.getSkuId(),
                                item.shopeeItemModelCode(),
                                item.shopeeItemName(),
                                item.shopeeModelName(),
                                item.quantity(),
                                item.returnedQuantity(),
                                item.unitPrice());
                    })
                    .toList();

            resolvedOrders.add(new ParsedShopeeImportBatch.ParsedOrder(
                    order.platformOrderNo(),
                    order.status(),
                    order.orderCreatedAt(),
                    order.completedAt(),
                    order.productTotalAmount(),
                    order.buyerShippingFee(),
                    order.sellerVoucher(),
                    order.sellerCoinCashback(),
                    order.transactionFee(),
                    order.serviceFee(),
                    order.paymentProcessingFee(),
                    order.returnShippingFee(),
                    resolvedItems));
        }

        return new ParsedShopeeImportBatch(resolvedOrders, ignoredUnpaidOrders, manualReviewOrders);
    }

    private Map<String, Integer> readHeaderIndexMap(Row headerRow) {
        Map<String, Integer> map = new HashMap<>();
        short lastCellNum = headerRow.getLastCellNum();
        for (int c = 0; c < lastCellNum; c++) {
            String text = readCellAsTrimmedString(headerRow.getCell(c));
            if (text != null && !text.isEmpty()) {
                // Strip UTF-8 BOM if present on first column
                if (c == 0 && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
                    text = text.substring(1).trim();
                }
                map.putIfAbsent(text, c);
            }
        }
        return map;
    }

    private Map<ExcelSystemField, Integer> resolveAndValidateColumns(
            Map<ExcelSystemField, ExcelColumnMapping> mappingByField,
            Map<String, Integer> headerIndexMap) {
        Map<ExcelSystemField, Integer> colIdxByField = new EnumMap<>(ExcelSystemField.class);
        List<Map<String, String>> missingColumns = new ArrayList<>();

        for (Map.Entry<ExcelSystemField, ExcelColumnMapping> entry : mappingByField.entrySet()) {
            ExcelSystemField field = entry.getKey();
            ExcelColumnMapping mapping = entry.getValue();
            String expectedHeader = mapping.getExcelHeaderName() != null ? mapping.getExcelHeaderName().trim() : "";
            Integer colIdx = headerIndexMap.get(expectedHeader);
            if (colIdx != null) {
                colIdxByField.put(field, colIdx);
            } else if (Boolean.TRUE.equals(mapping.getIsRequired())) {
                Map<String, String> detail = new LinkedHashMap<>();
                detail.put("systemFieldKey", field.name());
                detail.put("expectedHeaderName", expectedHeader);
                missingColumns.add(detail);
            }
        }

        if (!missingColumns.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MISSING_EXCEL_COLUMNS",
                    "上傳的 Excel 缺少必填欄位標題，請確認檔案或欄位對照設定。",
                    missingColumns);
        }
        return colIdxByField;
    }

    private RawRowData extractRawRow(Row row, int excelRowNumber, Map<ExcelSystemField, Integer> colIdx) {
        String platformOrderNo = readRequiredString(row, colIdx.get(ExcelSystemField.ORDER_NO), "訂單編號", excelRowNumber);
        String rawStatus = readCellAsTrimmedString(row.getCell(colIdx.get(ExcelSystemField.ORDER_STATUS)));
        if (rawStatus == null) {
            rawStatus = "";
        }

        // If status is unknown, don't fail early on optional/item columns; allow collecting all unknown statuses
        if (mapRawStatus(rawStatus) == RawShopeeStatus.UNKNOWN) {
            return new RawRowData(
                    excelRowNumber, platformOrderNo, rawStatus, null, null,
                    ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY,
                    null, null, null, 0, 0, ZERO_MONEY);
        }

        // If unpaid, we still don't need strict parsing of item/fee columns since unpaid orders are ignored
        if (mapRawStatus(rawStatus) == RawShopeeStatus.UNPAID) {
            return new RawRowData(
                    excelRowNumber, platformOrderNo, rawStatus, null, null,
                    ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY,
                    null, null, null, 0, 0, ZERO_MONEY);
        }

        Instant orderCreatedAt = colIdx.containsKey(ExcelSystemField.ORDER_CREATED_AT)
                ? parseTaipeiDateTime(row.getCell(colIdx.get(ExcelSystemField.ORDER_CREATED_AT)), "訂單成立日期", excelRowNumber)
                : null;
        Instant completedAt = parseTaipeiDateTime(
                row.getCell(colIdx.get(ExcelSystemField.COMPLETED_AT)), "訂單完成時間", excelRowNumber);

        BigDecimal productTotal = parseNonNegativeMoney(
                row.getCell(colIdx.get(ExcelSystemField.PRODUCT_TOTAL)), "商品總價", excelRowNumber);
        BigDecimal buyerShippingFee = parseNonNegativeMoney(
                row.getCell(colIdx.get(ExcelSystemField.BUYER_SHIPPING_FEE)), "買家支付運費", excelRowNumber);

        // All platform fees & seller discounts are normalized via abs() to non-negative BigDecimal(scale=2)
        BigDecimal sellerVoucher = parseNormalizedAbsMoney(
                row.getCell(colIdx.get(ExcelSystemField.SELLER_VOUCHER)), "賣家負擔優惠券", excelRowNumber);
        BigDecimal sellerCoinCashback = parseNormalizedAbsMoney(
                row.getCell(colIdx.get(ExcelSystemField.SELLER_COIN_CASHBACK)), "賣家負擔蝦幣回饋券", excelRowNumber);
        BigDecimal transactionFee = parseNormalizedAbsMoney(
                row.getCell(colIdx.get(ExcelSystemField.TRANSACTION_FEE)), "成交手續費", excelRowNumber);
        BigDecimal serviceFee = parseNormalizedAbsMoney(
                row.getCell(colIdx.get(ExcelSystemField.SERVICE_FEE)), "其他服務費", excelRowNumber);
        BigDecimal paymentProcessingFee = parseNormalizedAbsMoney(
                row.getCell(colIdx.get(ExcelSystemField.PAYMENT_PROCESSING_FEE)), "金流與系統處理費", excelRowNumber);
        BigDecimal returnShippingFee = parseNormalizedAbsMoney(
                row.getCell(colIdx.get(ExcelSystemField.RETURN_SHIPPING_FEE)), "退貨運費", excelRowNumber);

        String itemId = readRequiredString(row, colIdx.get(ExcelSystemField.ITEM_ID), "商品ID", excelRowNumber);
        String modelId = readCellAsTrimmedString(row.getCell(colIdx.get(ExcelSystemField.MODEL_ID)));
        String shopeeItemModelCode = (modelId == null || modelId.isEmpty())
                ? itemId + "_0"
                : itemId + "_" + modelId;

        String itemName = readCellAsTrimmedString(row.getCell(colIdx.get(ExcelSystemField.ITEM_NAME)));
        String modelName = readCellAsTrimmedString(row.getCell(colIdx.get(ExcelSystemField.MODEL_NAME)));

        int qtyOrdered = parsePositiveInt(
                row.getCell(colIdx.get(ExcelSystemField.QTY_ORDERED)), "數量", excelRowNumber);
        int qtyReturned = parseNonNegativeInt(
                row.getCell(colIdx.get(ExcelSystemField.QTY_RETURNED)), "退貨數量", excelRowNumber);
        BigDecimal unitPrice = parseNonNegativeMoney(
                row.getCell(colIdx.get(ExcelSystemField.UNIT_PRICE)), "成交單價", excelRowNumber);

        return new RawRowData(
                excelRowNumber,
                platformOrderNo,
                rawStatus,
                orderCreatedAt,
                completedAt,
                productTotal,
                buyerShippingFee,
                sellerVoucher,
                sellerCoinCashback,
                transactionFee,
                serviceFee,
                paymentProcessingFee,
                returnShippingFee,
                shopeeItemModelCode,
                itemName,
                modelName,
                qtyOrdered,
                qtyReturned,
                unitPrice);
    }

    private List<AggregatedItem> aggregateItemsForOrder(String orderNo, List<RawRowData> rows) {
        Map<String, ItemAccumulator> accumulators = new LinkedHashMap<>();
        for (RawRowData row : rows) {
            ItemAccumulator acc = accumulators.computeIfAbsent(
                    row.shopeeItemModelCode(),
                    code -> new ItemAccumulator(code, row.shopeeItemName(), row.shopeeModelName()));
            acc.add(row.quantity(), row.returnedQuantity(), row.unitPrice(), row.shopeeItemName(), row.shopeeModelName());
        }

        List<AggregatedItem> result = new ArrayList<>(accumulators.size());
        for (ItemAccumulator acc : accumulators.values()) {
            if (acc.totalReturnedQuantity > acc.totalQuantity) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_RETURN_QUANTITY",
                        String.format("訂單 %s 商品 %s 退貨數量（%d）大於訂購數量（%d）",
                                orderNo, acc.shopeeItemModelCode, acc.totalReturnedQuantity, acc.totalQuantity));
            }
            BigDecimal weightedUnitPrice = acc.weightedPriceNumerator.divide(
                    BigDecimal.valueOf(acc.totalQuantity),
                    InventoryCostCalculator.MONEY_SCALE,
                    InventoryCostCalculator.ROUNDING);
            result.add(new AggregatedItem(
                    acc.shopeeItemModelCode,
                    acc.shopeeItemName,
                    acc.shopeeModelName,
                    acc.totalQuantity,
                    acc.totalReturnedQuantity,
                    weightedUnitPrice));
        }
        return result;
    }

    private Map<String, ShopeeSkuMapping> fetchActiveMappingsInChunks(List<String> codes) {
        Map<String, ShopeeSkuMapping> result = new HashMap<>();
        for (int i = 0; i < codes.size(); i += BATCH_QUERY_CHUNK_SIZE) {
            List<String> chunk = codes.subList(i, Math.min(i + BATCH_QUERY_CHUNK_SIZE, codes.size()));
            for (ShopeeSkuMapping mapping : shopeeSkuMappingMapper.selectActiveByCodes(chunk)) {
                result.put(mapping.getShopeeItemModelCode(), mapping);
            }
        }
        return result;
    }

    private boolean isRowCompletelyBlank(Row row) {
        short lastCellNum = row.getLastCellNum();
        if (lastCellNum <= 0) {
            return true;
        }
        for (int c = 0; c < lastCellNum; c++) {
            String value = readCellAsTrimmedString(row.getCell(c));
            if (value != null && !value.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private String readRequiredString(Row row, int colIdx, String fieldLabel, int excelRowNumber) {
        String value = readCellAsTrimmedString(row.getCell(colIdx));
        if (value == null || value.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EXCEL_ROW",
                    "第 " + excelRowNumber + " 列缺少必填欄位「" + fieldLabel + "」");
        }
        return value;
    }

    private String readCellAsTrimmedString(Cell cell) {
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType()
                : cell.getCellType();
        return switch (type) {
            case STRING -> {
                String s = cell.getStringCellValue();
                yield s != null ? s.trim() : null;
            }
            case NUMERIC -> NumberToTextConverter.toText(cell.getNumericCellValue()).trim();
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case BLANK, _NONE, ERROR -> null;
            default -> null;
        };
    }

    private BigDecimal parseRawDecimal(Cell cell, String fieldLabel, int excelRowNumber) {
        if (cell == null) {
            return BigDecimal.ZERO;
        }
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType()
                : cell.getCellType();
        if (type == CellType.BLANK || type == CellType._NONE) {
            return BigDecimal.ZERO;
        }
        if (type == CellType.NUMERIC) {
            return new BigDecimal(NumberToTextConverter.toText(cell.getNumericCellValue()));
        }
        if (type == CellType.STRING) {
            String raw = cell.getStringCellValue();
            if (raw == null) {
                return BigDecimal.ZERO;
            }
            String cleaned = raw.trim()
                    .replace(",", "")
                    .replace("NT$", "")
                    .replace("TWD", "")
                    .replace("$", "")
                    .trim();
            if (cleaned.isEmpty() || "-".equals(cleaned)) {
                return BigDecimal.ZERO;
            }
            try {
                return new BigDecimal(cleaned);
            } catch (NumberFormatException ex) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_EXCEL_ROW",
                        "第 " + excelRowNumber + " 列欄位「" + fieldLabel + "」數值格式錯誤：" + raw);
            }
        }
        throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_EXCEL_ROW",
                "第 " + excelRowNumber + " 列欄位「" + fieldLabel + "」格式錯誤");
    }

    private BigDecimal parseNonNegativeMoney(Cell cell, String fieldLabel, int excelRowNumber) {
        BigDecimal value = parseRawDecimal(cell, fieldLabel, excelRowNumber)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EXCEL_ROW",
                    "第 " + excelRowNumber + " 列欄位「" + fieldLabel + "」不可為負數：" + value);
        }
        return value;
    }

    private BigDecimal parseNormalizedAbsMoney(Cell cell, String fieldLabel, int excelRowNumber) {
        return parseRawDecimal(cell, fieldLabel, excelRowNumber)
                .abs()
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
    }

    private int parsePositiveInt(Cell cell, String fieldLabel, int excelRowNumber) {
        int val = parseNonNegativeInt(cell, fieldLabel, excelRowNumber);
        if (val <= 0) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EXCEL_ROW",
                    "第 " + excelRowNumber + " 列欄位「" + fieldLabel + "」必須大於 0");
        }
        return val;
    }

    private int parseNonNegativeInt(Cell cell, String fieldLabel, int excelRowNumber) {
        BigDecimal bd = parseRawDecimal(cell, fieldLabel, excelRowNumber);
        try {
            int val = bd.intValueExact();
            if (val < 0) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_EXCEL_ROW",
                        "第 " + excelRowNumber + " 列欄位「" + fieldLabel + "」不可為負數：" + val);
            }
            return val;
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EXCEL_ROW",
                    "第 " + excelRowNumber + " 列欄位「" + fieldLabel + "」必須為整數：" + bd);
        }
    }

    private Instant parseTaipeiDateTime(Cell cell, String fieldLabel, int excelRowNumber) {
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType()
                : cell.getCellType();
        if (type == CellType.BLANK || type == CellType._NONE) {
            return null;
        }
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            LocalDateTime ldt = cell.getLocalDateTimeCellValue();
            return ldt != null ? ldt.atZone(DocumentNumberGenerator.TAIPEI_ZONE).toInstant() : null;
        }
        String raw = readCellAsTrimmedString(cell);
        if (raw == null || raw.isEmpty() || "-".equals(raw)) {
            return null;
        }

        // Try ISO OffsetDateTime first (if explicit offset is present)
        try {
            return OffsetDateTime.parse(raw).toInstant();
        } catch (DateTimeParseException ignored) {
            // Fall through to Taipei local datetime parsers
        }

        for (DateTimeFormatter formatter : TAIPEI_DATE_TIME_FORMATTERS) {
            try {
                LocalDateTime ldt = LocalDateTime.parse(raw, formatter);
                return ldt.atZone(DocumentNumberGenerator.TAIPEI_ZONE).toInstant();
            } catch (DateTimeParseException ignored) {
                // Try next format
            }
        }

        for (DateTimeFormatter formatter : TAIPEI_DATE_FORMATTERS) {
            try {
                LocalDate ld = LocalDate.parse(raw, formatter);
                return ld.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant();
            } catch (DateTimeParseException ignored) {
                // Try next format
            }
        }

        throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_EXCEL_ROW",
                "第 " + excelRowNumber + " 列欄位「" + fieldLabel + "」時間格式無法解析：" + raw);
    }

    private RawShopeeStatus mapRawStatus(String rawStatus) {
        if (rawStatus == null) {
            return RawShopeeStatus.UNKNOWN;
        }
        return switch (rawStatus.trim()) {
            case RAW_STATUS_UNPAID -> RawShopeeStatus.UNPAID;
            case RAW_STATUS_TO_SHIP -> RawShopeeStatus.TO_SHIP;
            case RAW_STATUS_SHIPPING -> RawShopeeStatus.SHIPPING;
            case RAW_STATUS_COMPLETED, RAW_STATUS_COMPLETED_IN_REVIEW -> RawShopeeStatus.COMPLETED;
            case RAW_STATUS_CANCELLED -> RawShopeeStatus.CANCELLED;
            default -> RawShopeeStatus.UNKNOWN;
        };
    }

    private enum RawShopeeStatus {
        UNPAID,
        TO_SHIP,
        SHIPPING,
        COMPLETED,
        CANCELLED,
        UNKNOWN;

        SalesOrderStatus toSalesOrderStatus() {
            return switch (this) {
                case TO_SHIP -> SalesOrderStatus.TO_SHIP;
                case SHIPPING -> SalesOrderStatus.SHIPPING;
                case COMPLETED -> SalesOrderStatus.COMPLETED;
                case CANCELLED -> SalesOrderStatus.CANCELLED;
                default -> throw new IllegalStateException("Unexpected status: " + this);
            };
        }
    }

    private record RawRowData(
            int excelRowNumber,
            String platformOrderNo,
            String rawStatus,
            Instant orderCreatedAt,
            Instant completedAt,
            BigDecimal productTotalAmount,
            BigDecimal buyerShippingFee,
            BigDecimal sellerVoucher,
            BigDecimal sellerCoinCashback,
            BigDecimal transactionFee,
            BigDecimal serviceFee,
            BigDecimal paymentProcessingFee,
            BigDecimal returnShippingFee,
            String shopeeItemModelCode,
            String shopeeItemName,
            String shopeeModelName,
            int quantity,
            int returnedQuantity,
            BigDecimal unitPrice
    ) {
    }

    private record UnboundCandidate(
            String shopeeItemModelCode,
            String shopeeItemName,
            String shopeeModelName
    ) {
    }

    private record AggregatedItem(
            String shopeeItemModelCode,
            String shopeeItemName,
            String shopeeModelName,
            int quantity,
            int returnedQuantity,
            BigDecimal unitPrice
    ) {
    }

    private record PreMappedOrder(
            String platformOrderNo,
            SalesOrderStatus status,
            Instant orderCreatedAt,
            Instant completedAt,
            BigDecimal productTotalAmount,
            BigDecimal buyerShippingFee,
            BigDecimal sellerVoucher,
            BigDecimal sellerCoinCashback,
            BigDecimal transactionFee,
            BigDecimal serviceFee,
            BigDecimal paymentProcessingFee,
            BigDecimal returnShippingFee,
            List<AggregatedItem> items
    ) {
    }

    private static final class ItemAccumulator {
        private final String shopeeItemModelCode;
        private String shopeeItemName;
        private String shopeeModelName;
        private int totalQuantity = 0;
        private int totalReturnedQuantity = 0;
        private BigDecimal weightedPriceNumerator = BigDecimal.ZERO;

        private ItemAccumulator(String code, String itemName, String modelName) {
            this.shopeeItemModelCode = code;
            this.shopeeItemName = itemName;
            this.shopeeModelName = modelName;
        }

        private void add(int qty, int returnedQty, BigDecimal unitPrice, String itemName, String modelName) {
            if ((this.shopeeItemName == null || this.shopeeItemName.isBlank()) && itemName != null && !itemName.isBlank()) {
                this.shopeeItemName = itemName;
            }
            if ((this.shopeeModelName == null || this.shopeeModelName.isBlank()) && modelName != null && !modelName.isBlank()) {
                this.shopeeModelName = modelName;
            }
            this.totalQuantity += qty;
            this.totalReturnedQuantity += returnedQty;
            this.weightedPriceNumerator = this.weightedPriceNumerator.add(
                    unitPrice.multiply(BigDecimal.valueOf(qty)));
        }
    }
}
