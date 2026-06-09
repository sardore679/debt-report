package uz.qarzdorlik.crm.service.telegram.keyboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Component;
import uz.qarzdorlik.crm.service.telegram.dto.InlineKeyboardButton;
import uz.qarzdorlik.crm.service.telegram.dto.InlineKeyboardMarkup;
import uz.qarzdorlik.crm.service.telegram.dto.ReplyKeyboardButton;
import uz.qarzdorlik.crm.service.telegram.dto.ReplyKeyboardMarkup;
import uz.qarzdorlik.crm.service.telegram.dto.ReplyKeyboardRemove;

@Component
public class BotKeyboardFactory {

    public InlineKeyboardButton button(String text, String callbackData) {
        return new InlineKeyboardButton(text, callbackData);
    }

    public InlineKeyboardButton urlButton(String text, String url) {
        return InlineKeyboardButton.url(text, url);
    }

    public ReplyKeyboardButton contactButton(String text) {
        return new ReplyKeyboardButton(text, true);
    }

    public List<InlineKeyboardButton> row(InlineKeyboardButton... buttons) {
        return Arrays.asList(buttons);
    }

    @SafeVarargs
    public final InlineKeyboardMarkup keyboard(List<InlineKeyboardButton>... rows) {
        return new InlineKeyboardMarkup(Arrays.asList(rows));
    }

    public InlineKeyboardMarkup adminMainMenu() {
        return adminMainMenu(0);
    }

    public InlineKeyboardMarkup adminMainMenu(long unreadPendingPaymentsCount) {
        String pendingPaymentsLabel = unreadPendingPaymentsCount > 0
                ? "\uD83E\uDDFE Cheklar (" + unreadPendingPaymentsCount + ")"
                : "\uD83E\uDDFE Cheklar";
        return keyboard(
                row(button("\u2795 Qarzdor qo'shish", "admin:add"), button("\uD83D\uDCCB Ro'yxat", "admin:list:0")),
                row(button("\uD83D\uDCCA Statistikalar", "admin:stats"), button("\uD83D\uDCB0 Filter", "admin:filter")),
                row(button("\uD83D\uDCB8 To'lov yangilash", "admin:update"), button("\uD83D\uDDD1 O'chirish", "admin:delete")),
                row(button("\uD83D\uDCB3 Karta ma'lumotlari", "admin:bank:list"), button(pendingPaymentsLabel, "admin:payments:0")),
                row(button("\uD83D\uDD0E Qidiruv", "admin:search"), button("\u23F0 Deadline", "admin:deadlines:0")),
                row(button("\uD83D\uDCD1 Hisobotlar", "admin:export"))
        );
    }

    public InlineKeyboardMarkup userMainMenu() {
        return keyboard(
                row(button("\uD83D\uDCCA Mening qarzim", "user:dashboard"), button("\u23F3 Muddat", "user:due")),
                row(button("\uD83D\uDCB3 To'lov qilish", "user:payment"), button("\uD83E\uDDFE To'lov tarixi", "user:history")),
                row(button("\uD83C\uDFE6 Karta ma'lumotlari", "user:accounts"))
        );
    }

    public InlineKeyboardMarkup backCancel() {
        return keyboard(row(button("\u2B05\uFE0F Orqaga", "nav:back"), button("\u274C Bekor qilish", "nav:cancel")));
    }

    public InlineKeyboardMarkup cancelOnly() {
        return keyboard(row(button("\u274C Bekor qilish", "nav:cancel")));
    }

    public InlineKeyboardMarkup yesNo(String yesCallback, String noCallback) {
        return keyboard(row(button("\u2705 Ha", yesCallback), button("\u274C Yo'q", noCallback)));
    }

    public InlineKeyboardMarkup withRows(List<List<InlineKeyboardButton>> rows) {
        return new InlineKeyboardMarkup(rows);
    }

    public InlineKeyboardMarkup paged(List<List<InlineKeyboardButton>> baseRows,
                                      Integer prevPage,
                                      String prevPrefix,
                                      Integer nextPage,
                                      String nextPrefix) {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>(baseRows);
        List<InlineKeyboardButton> pagination = new ArrayList<>();
        if (prevPage != null && prevPage >= 0) {
            pagination.add(button("\u2B05\uFE0F Oldingi", prevPrefix + prevPage));
        }
        if (nextPage != null && nextPage >= 0) {
            pagination.add(button("Keyingi \u27A1\uFE0F", nextPrefix + nextPage));
        }
        if (!pagination.isEmpty()) {
            rows.add(pagination);
        }
        rows.add(row(button("\uD83C\uDFE0 Menyu", "menu:main")));
        return new InlineKeyboardMarkup(rows);
    }

    public ReplyKeyboardMarkup requestOwnPhoneKeyboard() {
        return new ReplyKeyboardMarkup(
                List.of(List.of(contactButton("\uD83D\uDCF1 Telefon raqamimni yuborish"))),
                true,
                true
        );
    }

    public ReplyKeyboardRemove removeReplyKeyboard() {
        return new ReplyKeyboardRemove(true);
    }
}
