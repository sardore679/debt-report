package uz.qarzdorlik.crm.service.telegram;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import uz.qarzdorlik.crm.config.BotProperties;
import uz.qarzdorlik.crm.service.SystemSettingService;
import uz.qarzdorlik.crm.service.telegram.dto.TelegramUpdate;

@Component
public class TelegramUpdatePoller {

    private static final Logger LOGGER = LoggerFactory.getLogger(TelegramUpdatePoller.class);
    private static final String LAST_UPDATE_KEY = "telegram.last-update-id";

    private final TelegramBotApiClient telegramBotApiClient;
    private final TelegramUpdateDispatcher telegramUpdateDispatcher;
    private final SystemSettingService systemSettingService;
    private final BotProperties botProperties;

    public TelegramUpdatePoller(TelegramBotApiClient telegramBotApiClient,
                                TelegramUpdateDispatcher telegramUpdateDispatcher,
                                SystemSettingService systemSettingService,
                                BotProperties botProperties) {
        this.telegramBotApiClient = telegramBotApiClient;
        this.telegramUpdateDispatcher = telegramUpdateDispatcher;
        this.systemSettingService = systemSettingService;
        this.botProperties = botProperties;
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 5000)
    public void poll() {
        String lastUpdateKey = lastUpdateKey();
        long nextOffset = systemSettingService.getLong(lastUpdateKey, 0L) + 1;
        try {
            List<TelegramUpdate> updates = telegramBotApiClient.getUpdates(nextOffset);
            for (TelegramUpdate update : updates) {
                try {
                    telegramUpdateDispatcher.handle(update);
                } catch (Throwable throwable) {
                    LOGGER.error("Telegram update critical xatolik updateId={}", update.updateId(), throwable);
                } finally {
                    // Xatolik bo'lsa ham update qayta-qayta aylanib ketmasligi uchun offset saqlanadi.
                    systemSettingService.put(lastUpdateKey, update.updateId().toString());
                }
            }
        } catch (Throwable exception) {
            LOGGER.error("Telegram polling xatoligi", exception);
        }
    }

    private String lastUpdateKey() {
        String sanitizedBotUsername = botProperties.botUsername().replaceAll("[^A-Za-z0-9_.-]", "_");
        return LAST_UPDATE_KEY + "." + sanitizedBotUsername;
    }
}
