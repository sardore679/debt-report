package uz.qarzdorlik.crm.dto;

import java.math.BigDecimal;
import java.util.List;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;

public record UserDashboardDto(
        String fullName,
        String phoneNumber,
        BigDecimal totalDebt,
        BigDecimal totalPaid,
        BigDecimal totalRemaining,
        DebtStatus overallStatus,
        Long daysLeft,
        String motivationText,
        List<DebtBriefDto> debts,
        List<BankAccountDto> bankAccounts
) {
}
