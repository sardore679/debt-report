package uz.qarzdorlik.crm.dto;

public record BankAccountDto(
        Long id,
        String bankName,
        String holderName,
        String cardNumber,
        String note
) {
}
