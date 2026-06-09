package uz.qarzdorlik.crm.service.telegram.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AnswerCallbackRequest(
        @JsonProperty("callback_query_id") String callbackQueryId,
        String text
) {
}
