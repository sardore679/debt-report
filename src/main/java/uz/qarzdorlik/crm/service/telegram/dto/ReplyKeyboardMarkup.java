package uz.qarzdorlik.crm.service.telegram.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record ReplyKeyboardMarkup(
        List<List<ReplyKeyboardButton>> keyboard,
        @JsonProperty("resize_keyboard") Boolean resizeKeyboard,
        @JsonProperty("one_time_keyboard") Boolean oneTimeKeyboard
) {
}
