package com.apparel.erp.sales.service;

import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.sales.dto.ShopeeImportSummaryResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Orchestrates the two-phase Shopee Excel batch import:
 * - Phase 1 (ShopeeExcelParser): runs WITHOUT any DB transaction or locks.
 * - Phase 2 (ShopeeImportPhase2Executor): runs in a single atomic @Transactional(rollbackFor = Exception.class).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShopeeImportService {

    private final ShopeeExcelParser shopeeExcelParser;
    private final ShopeeImportPhase2Executor phase2Executor;

    public ShopeeImportSummaryResponse importShopeeExcel(MultipartFile file, Long operatorId) {
        return importShopeeExcel(file, null, operatorId);
    }

    public ShopeeImportSummaryResponse importShopeeExcel(MultipartFile file, String password, Long operatorId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "EMPTY_UPLOAD_FILE", "請選擇要上傳的蝦皮 Excel (.xlsx) 檔案");
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null && !originalFilename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_FILE_TYPE", "僅支援上傳 .xlsx 格式之蝦皮報表");
        }

        try (InputStream is = file.getInputStream()) {
            return importShopeeExcel(is, password, operatorId);
        } catch (IOException ex) {
            log.warn("Failed to read uploaded Excel file stream", ex);
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_EXCEL_FILE",
                    "無法讀取上傳的 .xlsx 檔案，請確認檔案格式正確");
        }
    }

    public ShopeeImportSummaryResponse importShopeeExcel(InputStream excelStream, Long operatorId) {
        return importShopeeExcel(excelStream, null, operatorId);
    }

    public ShopeeImportSummaryResponse importShopeeExcel(InputStream excelStream, String password, Long operatorId) {
        // Phase 1: Pure in-memory parsing & pre-validation (no DB transaction, no locks)
        ParsedShopeeImportBatch batch = shopeeExcelParser.parseAndPreValidate(excelStream, password);

        // Phase 2: Single atomic transaction with ascending sku_id pessimistic locks
        return phase2Executor.executeBatch(batch, operatorId);
    }
}
