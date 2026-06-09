package uz.qarzdorlik.crm.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record QuickDebtorCreateRequest(
        @NotBlank String firstName,
        @NotBlank String phoneNumber,
        @NotNull @DecimalMin("0.01") BigDecimal totalAmount
) {
}
