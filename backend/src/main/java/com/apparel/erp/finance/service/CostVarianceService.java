package com.apparel.erp.finance.service;

import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.finance.domain.CostVarianceReferenceType;
import com.apparel.erp.finance.domain.CostVarianceType;
import com.apparel.erp.finance.domain.CostVarianceView;
import com.apparel.erp.finance.dto.CostVarianceResponse;
import com.apparel.erp.finance.mapper.CostVarianceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CostVarianceService {

    private final CostVarianceMapper costVarianceMapper;

    public PageResponse<CostVarianceResponse> listCostVariances(
            CostVarianceType varianceType,
            CostVarianceReferenceType referenceType,
            Long referenceId,
            LocalDate startDate,
            LocalDate endDate,
            Integer page,
            Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String varianceTypeStr = varianceType != null ? varianceType.name() : null;
        String referenceTypeStr = referenceType != null ? referenceType.name() : null;

        Instant startUtc = startDate != null
                ? startDate.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;
        Instant endUtc = endDate != null
                ? endDate.plusDays(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;

        long total = costVarianceMapper.countByCondition(
                varianceTypeStr, referenceTypeStr, referenceId, startUtc, endUtc);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<CostVarianceResponse> items = costVarianceMapper.selectPageByCondition(
                        varianceTypeStr, referenceTypeStr, referenceId, startUtc, endUtc, offset, normalizedSize)
                .stream()
                .map(this::toResponse)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    private CostVarianceResponse toResponse(CostVarianceView v) {
        return new CostVarianceResponse(
                v.getId(),
                v.getVarianceType(),
                v.getReferenceType(),
                v.getReferenceId(),
                v.getReferenceNo(),
                v.getVarianceAmount(),
                v.getOccurredAt(),
                v.getNote(),
                v.getCreatedBy(),
                v.getCreatedByName(),
                v.getCreatedAt()
        );
    }
}
