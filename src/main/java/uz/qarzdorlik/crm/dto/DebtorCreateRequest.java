package uz.qarzdorlik.crm.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;

public record DebtorCreateRequest(
        @NotBlank String firstName,
        @NotBlank String lastName,
        String middleName,
        @Positive Integer age,
        @NotBlank String phoneNumber,
        @NotBlank String address,
        @NotNull LocalDate debtDate,
        @NotBlank String reasonText,
        String reasonPhotoFileId,
        @NotNull @DecimalMin("0.01") BigDecimal totalAmount,
        @NotNull LocalDate dueDate,
        String note
) {
}
