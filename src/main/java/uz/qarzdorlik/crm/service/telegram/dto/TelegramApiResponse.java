package uz.qarzdorlik.crm.service.telegram.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TelegramApiResponse<T>(
        boolean ok,
        T result,
        String description
) {
}
