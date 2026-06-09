package uz.qarzdorlik.crm.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record DebtUpdateByPhoneRequest(
        @NotBlank String phoneNumber,
        boolean fullyPaid,
        @DecimalMin("0.01") BigDecimal amount
) {
}
