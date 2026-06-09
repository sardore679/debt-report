package uz.qarzdorlik.crm.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import uz.qarzdorlik.crm.domain.enums.PaymentStatus;

public record PaymentHistoryDto(
        Long paymentId,
        Long debtId,
        BigDecimal amount,
        PaymentStatus status,
        String receiptFileId,
        String receiptCaption,
        OffsetDateTime createdAt,
        OffsetDateTime processedAt,
        String adminComment
) {
}
