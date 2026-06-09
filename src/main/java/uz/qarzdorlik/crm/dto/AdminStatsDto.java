package uz.qarzdorlik.crm.dto;

import java.math.BigDecimal;

public record AdminStatsDto(
        BigDecimal weeklyDebts,
        BigDecimal monthlyDebts,
        BigDecimal yearlyDebts,
        BigDecimal totalPaidAmount,
        BigDecimal totalUnpaidAmount,
        long paidUsersCount,
        long unpaidUsersCount,
        long partialUsersCount
) {
}
