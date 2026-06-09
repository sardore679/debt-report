package uz.qarzdorlik.crm.service.telegram.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SendPhotoRequest(
        @JsonProperty("chat_id") Long chatId,
        String photo,
        String caption,
        @JsonProperty("reply_markup") InlineKeyboardMarkup replyMarkup
) {
}
