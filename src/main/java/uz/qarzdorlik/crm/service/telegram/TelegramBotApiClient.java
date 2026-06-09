package uz.qarzdorlik.crm.service.telegram;

import java.io.ByteArrayInputStream;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import uz.qarzdorlik.crm.config.BotProperties;
import uz.qarzdorlik.crm.service.telegram.dto.AnswerCallbackRequest;
import uz.qarzdorlik.crm.service.telegram.dto.InlineKeyboardMarkup;
import uz.qarzdorlik.crm.service.telegram.dto.SendMessageRequest;
import uz.qarzdorlik.crm.service.telegram.dto.SendPhotoRequest;
import uz.qarzdorlik.crm.service.telegram.dto.TelegramApiResponse;
import uz.qarzdorlik.crm.service.telegram.dto.TelegramUpdate;

@Component
public class TelegramBotApiClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(TelegramBotApiClient.class);

    private final RestClient restClient;
    private final BotProperties botProperties;

    public TelegramBotApiClient(BotProperties botProperties) {
        this.botProperties = botProperties;
        this.restClient = RestClient.builder()
                .baseUrl("https://api.telegram.org/bot" + botProperties.token())
                .build();
    }

    public List<TelegramUpdate> getUpdates(long offset) {
        TelegramApiResponse<List<TelegramUpdate>> response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/getUpdates")
                        .queryParam("timeout", botProperties.pollTimeoutSeconds())
                        .queryParam("offset", offset)
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        if (response == null || !response.ok()) {
            throw new IllegalStateException("Telegram getUpdates xatoligi");
        }
        return response.result() == null ? List.of() : response.result();
    }

    public void sendText(Long chatId, String text, Object replyMarkup) {
        execute("/sendMessage", new SendMessageRequest(chatId, text, replyMarkup), new ParameterizedTypeReference<TelegramApiResponse<Object>>() {
        });
    }

    public void sendPhoto(Long chatId, String fileId, String caption, InlineKeyboardMarkup replyMarkup) {
        execute("/sendPhoto", new SendPhotoRequest(chatId, fileId, caption, replyMarkup), new ParameterizedTypeReference<TelegramApiResponse<Object>>() {
        });
    }

    public void answerCallback(String callbackQueryId, String text) {
        execute("/answerCallbackQuery", new AnswerCallbackRequest(callbackQueryId, text), new ParameterizedTypeReference<TelegramApiResponse<Object>>() {
        });
    }

    public void sendDocument(Long chatId, String filename, byte[] bytes, String caption) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("chat_id", chatId.toString());
        parts.add("caption", caption);
        parts.add("document", new NamedInputStreamResource(bytes, filename));
        TelegramApiResponse<Object> response = restClient.post()
                .uri("/sendDocument")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        if (response == null || !response.ok()) {
            LOGGER.error("Telegram sendDocument xatoligi: {}", response == null ? "null" : response.description());
        }
    }

    private <T> void execute(String path, Object body, ParameterizedTypeReference<TelegramApiResponse<T>> typeReference) {
        TelegramApiResponse<T> response = restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(typeReference);
        if (response == null || !response.ok()) {
            LOGGER.error("Telegram API xatoligi path={} description={}", path, response == null ? "null" : response.description());
        }
    }

    private static final class NamedInputStreamResource extends InputStreamResource {

        private final String filename;

        private NamedInputStreamResource(byte[] bytes, String filename) {
            super(new ByteArrayInputStream(bytes));
            this.filename = filename;
        }

        @Override
        public String getFilename() {
            return filename;
        }

        @Override
        public long contentLength() {
            return -1;
        }
    }
}
