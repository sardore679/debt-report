package uz.qarzdorlik.crm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;

public record DebtBriefDto(
        Long debtId,
        LocalDate debtDate,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal remainingAmount,
        LocalDate dueDate,
        DebtStatus status
) {
}
