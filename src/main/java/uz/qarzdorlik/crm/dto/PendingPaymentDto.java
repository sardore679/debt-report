package uz.qarzdorlik.crm.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;
import uz.qarzdorlik.crm.domain.enums.PaymentStatus;

public record PendingPaymentDto(
        Long paymentId,
        Long debtId,
        Long userId,
        String fullName,
        String phoneNumber,
        BigDecimal debtTotalAmount,
        BigDecimal debtPaidAmount,
        BigDecimal requestedAmount,
        String receiptFileId,
        String receiptCaption,
        PaymentStatus paymentStatus,
        DebtStatus debtStatus,
        OffsetDateTime createdAt
) {
}
