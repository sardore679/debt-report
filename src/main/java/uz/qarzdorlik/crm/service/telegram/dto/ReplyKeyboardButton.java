package uz.qarzdorlik.crm.service.telegram.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ReplyKeyboardButton(
        String text,
        @JsonProperty("request_contact") Boolean requestContact
) {
}
