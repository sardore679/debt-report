package uz.qarzdorlik.crm.dto;

import jakarta.validation.constraints.NotBlank;

public record BankAccountCreateRequest(
        @NotBlank String bankName,
        @NotBlank String holderName,
        @NotBlank String cardNumber,
        String note
) {
}
