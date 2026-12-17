package com.apparel.erp.common.sequence;

import com.apparel.erp.common.mapper.DocumentSequenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Lock-free document number generator backed by SQL Server SEQUENCEs.
 * Format: {PREFIX}-{yyyyMMdd}-{6-digit zero-padded sequence}
 * Date is always computed in Asia/Taipei timezone.
 */
@Service
@RequiredArgsConstructor
public class DocumentNumberGenerator {

    public static final ZoneId TAIPEI_ZONE = ZoneId.of("Asia/Taipei");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final DocumentSequenceMapper sequenceMapper;

    public String next(DocumentSequenceType type) {
        return next(type, Instant.now());
    }

    public String next(DocumentSequenceType type, Instant now) {
        if (type == null) {
            throw new IllegalArgumentException("DocumentSequenceType must not be null");
        }
        long seq = switch (type) {
            case PO -> sequenceMapper.nextPoSeq();
            case PAY -> sequenceMapper.nextPaymentSeq();
            case PR -> sequenceMapper.nextPurchaseReturnSeq();
            case ADJ -> sequenceMapper.nextAdjustmentSeq();
            case EXP -> sequenceMapper.nextExpenseSeq();
            case SR -> sequenceMapper.nextSalesReturnSeq();
        };
        String datePart = DATE_FORMATTER.format(now.atZone(TAIPEI_ZONE));
        return String.format("%s-%s-%06d", type.getPrefix(), datePart, seq);
    }
}
