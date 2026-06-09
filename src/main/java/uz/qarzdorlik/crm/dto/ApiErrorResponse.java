package uz.qarzdorlik.crm.dto;

import java.time.OffsetDateTime;

public record ApiErrorResponse(
        String message,
        OffsetDateTime timestamp
) {
}
