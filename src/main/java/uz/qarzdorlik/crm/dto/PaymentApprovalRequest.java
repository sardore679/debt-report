package uz.qarzdorlik.crm.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PaymentApprovalRequest(
        @NotNull Long paymentId,
        boolean fullApprove,
        @DecimalMin("0.01") BigDecimal approvedAmount,
        String adminComment
) {
}
