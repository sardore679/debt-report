package uz.qarzdorlik.crm.service.telegram.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record InlineKeyboardButton(
        String text,
        @JsonProperty("callback_data") String callbackData,
        String url
) {

    public InlineKeyboardButton(String text, String callbackData) {
        this(text, callbackData, null);
    }

    public static InlineKeyboardButton url(String text, String url) {
        return new InlineKeyboardButton(text, null, url);
    }
}
