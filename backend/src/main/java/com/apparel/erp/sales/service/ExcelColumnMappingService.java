package com.apparel.erp.sales.service;

import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.sales.domain.ExcelColumnMapping;
import com.apparel.erp.sales.domain.ExcelSystemField;
import com.apparel.erp.sales.dto.ExcelColumnMappingItemRequest;
import com.apparel.erp.sales.dto.ExcelColumnMappingResponse;
import com.apparel.erp.sales.dto.UpdateExcelColumnMappingsRequest;
import com.apparel.erp.sales.mapper.ExcelColumnMappingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ExcelColumnMappingService {

    private final ExcelColumnMappingMapper excelColumnMappingMapper;

    public List<ExcelColumnMappingResponse> listMappings() {
        List<ExcelColumnMapping> rows = excelColumnMappingMapper.selectAll();
        return rows.stream()
                .sorted(Comparator.comparingInt(m -> ExcelSystemField.fromKey(m.getSystemFieldKey())
                        .map(Enum::ordinal)
                        .orElse(Integer.MAX_VALUE)))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ExcelColumnMappingResponse> updateMappings(UpdateExcelColumnMappingsRequest request) {
        Map<ExcelSystemField, String> normalized = new LinkedHashMap<>();
        Map<String, String> headerToField = new HashMap<>();

        for (ExcelColumnMappingItemRequest item : request.mappings()) {
            String key = item.systemFieldKey().trim();
            String headerName = item.excelHeaderName().trim();

            ExcelSystemField field = ExcelSystemField.fromKey(key)
                    .orElseThrow(() -> new BusinessException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_EXCEL_SYSTEM_FIELD",
                            "不支援的系統欄位代碼：" + key));

            if (normalized.containsKey(field)) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "DUPLICATE_EXCEL_SYSTEM_FIELD",
                        "系統欄位代碼不可重複：" + key);
            }
            if (headerName.isEmpty()) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "BLANK_EXCEL_HEADER_NAME",
                        "Excel 欄位標題不可為空白：" + key);
            }
            String existingOwner = headerToField.putIfAbsent(headerName, field.name());
            if (existingOwner != null) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "DUPLICATE_EXCEL_HEADER_NAME",
                        "Excel 欄位標題「" + headerName + "」不可同時對應多個系統欄位：" + existingOwner + ", " + field.name());
            }
            normalized.put(field, headerName);
        }

        // Verify all required system fields are present
        List<String> missingRequired = new ArrayList<>();
        for (ExcelSystemField requiredField : ExcelSystemField.requiredFields()) {
            if (!normalized.containsKey(requiredField)) {
                missingRequired.add(requiredField.name());
            }
        }
        if (!missingRequired.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MISSING_REQUIRED_COLUMN_MAPPING",
                    "缺少必填系統欄位對照：" + String.join(", ", missingRequired),
                    missingRequired);
        }

        // Upsert all submitted mappings
        Set<String> existingKeys = new HashSet<>();
        for (ExcelColumnMapping existing : excelColumnMappingMapper.selectAll()) {
            existingKeys.add(existing.getSystemFieldKey());
        }

        for (Map.Entry<ExcelSystemField, String> entry : normalized.entrySet()) {
            ExcelSystemField field = entry.getKey();
            ExcelColumnMapping entity = new ExcelColumnMapping();
            entity.setSystemFieldKey(field.name());
            entity.setExcelHeaderName(entry.getValue());
            entity.setIsRequired(field.isRequired());

            if (existingKeys.contains(field.name())) {
                excelColumnMappingMapper.updateBySystemFieldKey(entity);
            } else {
                excelColumnMappingMapper.insert(entity);
            }
        }

        return listMappings();
    }

    private ExcelColumnMappingResponse toResponse(ExcelColumnMapping m) {
        return new ExcelColumnMappingResponse(
                m.getId(),
                m.getSystemFieldKey(),
                m.getExcelHeaderName(),
                m.getIsRequired(),
                toOffsetDateTime(m.getUpdatedAt())
        );
    }

    private OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
