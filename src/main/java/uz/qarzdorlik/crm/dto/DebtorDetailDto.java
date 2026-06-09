package uz.qarzdorlik.crm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;

public record DebtorDetailDto(
        Long debtId,
        Long userId,
        String firstName,
        String lastName,
        String middleName,
        Integer age,
        String phoneNumber,
        String address,
        LocalDate debtDate,
        String reasonText,
        String reasonPhotoFileId,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal remainingAmount,
        LocalDate dueDate,
        String note,
        DebtStatus status
) {
}
