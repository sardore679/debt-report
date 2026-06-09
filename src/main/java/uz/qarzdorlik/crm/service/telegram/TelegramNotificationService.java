package uz.qarzdorlik.crm.service.telegram;

import java.util.List;
import org.springframework.stereotype.Service;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.domain.entity.AppUser;
import uz.qarzdorlik.crm.service.NotificationService;

@Service
public class TelegramNotificationService implements NotificationService {

    private final TelegramBotApiClient telegramBotApiClient;

    public TelegramNotificationService(TelegramBotApiClient telegramBotApiClient) {
        this.telegramBotApiClient = telegramBotApiClient;
    }

    @Override
    public void notifyUser(AppUser user, String text) {
        if (user.getTelegramChatId() != null) {
            telegramBotApiClient.sendText(user.getTelegramChatId(), text, null);
        }
    }

    @Override
    public void notifyAdmins(List<Admin> admins, String text) {
        admins.forEach(admin -> notifyAdmin(admin, text));
    }

    @Override
    public void notifyAdmin(Admin admin, String text) {
        if (admin.getTelegramChatId() != null) {
            telegramBotApiClient.sendText(admin.getTelegramChatId(), text, null);
        }
    }
}
