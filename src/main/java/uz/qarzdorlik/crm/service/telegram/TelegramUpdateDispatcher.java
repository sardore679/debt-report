package uz.qarzdorlik.crm.service.telegram;

import java.math.BigDecimal;
import java.net.URI;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.config.ApplicationProperties;
import uz.qarzdorlik.crm.config.BotProperties;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.domain.entity.AppUser;
import uz.qarzdorlik.crm.domain.entity.ConversationSession;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.domain.entity.Payment;
import uz.qarzdorlik.crm.domain.enums.ConversationState;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;
import uz.qarzdorlik.crm.domain.enums.PaymentStatus;
import uz.qarzdorlik.crm.domain.enums.SessionActorType;
import uz.qarzdorlik.crm.dto.AdminStatsDto;
import uz.qarzdorlik.crm.dto.BankAccountCreateRequest;
import uz.qarzdorlik.crm.dto.BankAccountDto;
import uz.qarzdorlik.crm.dto.DebtListItemDto;
import uz.qarzdorlik.crm.dto.DebtorCreateRequest;
import uz.qarzdorlik.crm.dto.DebtorDetailDto;
import uz.qarzdorlik.crm.dto.PaymentApprovalRequest;
import uz.qarzdorlik.crm.dto.PaymentHistoryDto;
import uz.qarzdorlik.crm.dto.PendingPaymentDto;
import uz.qarzdorlik.crm.dto.QuickDebtorCreateRequest;
import uz.qarzdorlik.crm.dto.UserDashboardDto;
import uz.qarzdorlik.crm.exception.BusinessException;
import uz.qarzdorlik.crm.exception.NotFoundException;
import uz.qarzdorlik.crm.service.AdminService;
import uz.qarzdorlik.crm.service.BankAccountService;
import uz.qarzdorlik.crm.service.ConversationService;
import uz.qarzdorlik.crm.service.DebtService;
import uz.qarzdorlik.crm.service.InputParser;
import uz.qarzdorlik.crm.service.MoneyFormatter;
import uz.qarzdorlik.crm.service.PaymentService;
import uz.qarzdorlik.crm.service.PhoneNumberUtils;
import uz.qarzdorlik.crm.service.UserService;
import uz.qarzdorlik.crm.service.export.DebtExportService;
import uz.qarzdorlik.crm.service.export.ExportedFile;
import uz.qarzdorlik.crm.service.telegram.dto.InlineKeyboardButton;
import uz.qarzdorlik.crm.service.telegram.dto.InlineKeyboardMarkup;
import uz.qarzdorlik.crm.service.telegram.dto.TelegramCallbackQuery;
import uz.qarzdorlik.crm.service.telegram.dto.TelegramMessage;
import uz.qarzdorlik.crm.service.telegram.dto.TelegramPhotoSize;
import uz.qarzdorlik.crm.service.telegram.dto.TelegramUpdate;
import uz.qarzdorlik.crm.service.telegram.keyboard.BotKeyboardFactory;

@Component
public class TelegramUpdateDispatcher {

    private static final Logger LOGGER = LoggerFactory.getLogger(TelegramUpdateDispatcher.class);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final TelegramBotApiClient telegramBotApiClient;
    private final BotKeyboardFactory keyboardFactory;
    private final ConversationService conversationService;
    private final AdminService adminService;
    private final UserService userService;
    private final DebtService debtService;
    private final PaymentService paymentService;
    private final BankAccountService bankAccountService;
    private final DebtExportService debtExportService;
    private final BotProperties botProperties;
    private final ApplicationProperties applicationProperties;

    public TelegramUpdateDispatcher(TelegramBotApiClient telegramBotApiClient,
                                    BotKeyboardFactory keyboardFactory,
                                    ConversationService conversationService,
                                    AdminService adminService,
                                    UserService userService,
                                    DebtService debtService,
                                    PaymentService paymentService,
                                    BankAccountService bankAccountService,
                                    DebtExportService debtExportService,
                                    BotProperties botProperties,
                                    ApplicationProperties applicationProperties) {
        this.telegramBotApiClient = telegramBotApiClient;
        this.keyboardFactory = keyboardFactory;
        this.conversationService = conversationService;
        this.adminService = adminService;
        this.userService = userService;
        this.debtService = debtService;
        this.paymentService = paymentService;
        this.bankAccountService = bankAccountService;
        this.debtExportService = debtExportService;
        this.botProperties = botProperties;
        this.applicationProperties = applicationProperties;
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void handle(TelegramUpdate update) {
        try {
            if (update.callbackQuery() != null) {
                handleCallback(update.callbackQuery());
                return;
            }
            if (update.message() != null) {
                handleMessage(update.message());
            }
        } catch (BusinessException exception) {
            LOGGER.warn("Biznes xatolik: {}", exception.getMessage());
            sendError(update, exception.getMessage());
        } catch (Throwable exception) {
            LOGGER.error("Telegram update ishlanmadi updateId={}", update.updateId(), exception);
            sendError(update, "Xatolik yuz berdi. Iltimos, qayta urinib ko'ring.");
        }
    }

    private void handleMessage(TelegramMessage message) {
        if (message.from() == null || message.chat() == null) {
            return;
        }
        ConversationSession session = conversationService.getOrCreate(message.from().id(), message.chat().id());
        session = syncActorType(session, message.from().id());
        if (message.text() != null && ("/start".equals(message.text()) || "/menu".equals(message.text()))) {
            handleStart(session, message.chat().id(), message.from().id());
            return;
        }
        if (message.photo() != null && !message.photo().isEmpty()) {
            handlePhoto(session, message);
            return;
        }
        if (message.text() != null || message.contact() != null) {
            handleText(session, message);
            return;
        }
        telegramBotApiClient.sendText(message.chat().id(), "Bu turdagi xabar hozircha qo'llab-quvvatlanmaydi.", mainKeyboard(session));
    }

    private void handleStart(ConversationSession session, Long chatId, Long telegramUserId) {
        if (adminService.isAdmin(telegramUserId)) {
            session = conversationService.setActorType(session, SessionActorType.ADMIN);
            conversationService.reset(session);
            sendAdminMenu(chatId, telegramUserId);
            return;
        }

        if (userService.isUser(telegramUserId)) {
            session = conversationService.setActorType(session, SessionActorType.USER);
            conversationService.reset(session);
            sendUserMenu(chatId);
            return;
        }

        session = conversationService.setActorType(session, SessionActorType.GUEST);
        conversationService.setState(session, ConversationState.WAITING_CONTACT);
        telegramBotApiClient.sendText(
                chatId,
                """
                Assalomu alaykum.
                Botdan foydalanish uchun telefon raqamingizni yuboring.

                Pastdagi tugma orqali o'zingizning raqamingizni avtomatik yuborishingiz mumkin.
                Istasangiz, qo'lda ham yozishingiz mumkin.

                Namuna: +998901234567
                """,
                keyboardFactory.requestOwnPhoneKeyboard()
        );
    }

    private void handleText(ConversationSession session, TelegramMessage message) {
        switch (session.getState()) {
            case WAITING_CONTACT -> handlePhoneBinding(session, message);
            case ADMIN_QUICK_ADD_NAME, ADMIN_QUICK_ADD_PHONE, ADMIN_QUICK_ADD_TOTAL_AMOUNT,
                    ADMIN_ADD_FIRST_NAME, ADMIN_ADD_LAST_NAME, ADMIN_ADD_MIDDLE_NAME, ADMIN_ADD_AGE,
                    ADMIN_ADD_PHONE, ADMIN_ADD_ADDRESS, ADMIN_ADD_DATE, ADMIN_ADD_REASON,
                    ADMIN_ADD_REASON_PHOTO, ADMIN_ADD_TOTAL_AMOUNT, ADMIN_ADD_DUE_DATE, ADMIN_ADD_NOTE,
                    ADMIN_FILTER_MIN_AMOUNT, ADMIN_PAYMENT_LOOKUP_MODE, ADMIN_PAYMENT_LOOKUP_PHONE, ADMIN_PAYMENT_LOOKUP_NAME, ADMIN_PAYMENT_PARTIAL_AMOUNT,
                    ADMIN_DELETE_LOOKUP_PHONE, ADMIN_BANK_NAME, ADMIN_BANK_HOLDER, ADMIN_BANK_CARD,
                    ADMIN_BANK_NOTE, ADMIN_SEARCH_QUERY -> handleAdminTextState(session, message.chat().id(), message.text());
            case USER_PAYMENT_AMOUNT -> handleUserTextState(session, message.chat().id(), message.from().id(), message.text());
            case USER_PAYMENT_SELECT_ACCOUNT -> telegramBotApiClient.sendText(
                    message.chat().id(),
                    "Iltimos, pastdagi tugmalar orqali to'lov kartasini tanlang.",
                    keyboardFactory.backCancel()
            );
            case USER_PAYMENT_RECEIPT -> telegramBotApiClient.sendText(message.chat().id(), "Iltimos, chek rasmini yuboring.", keyboardFactory.backCancel());
            default -> {
                if (session.getActorType() == SessionActorType.ADMIN) {
                    sendAdminMenu(message.chat().id(), session.getTelegramUserId());
                } else if (session.getActorType() == SessionActorType.USER) {
                    sendUserMenu(message.chat().id());
                } else {
                    handleStart(session, message.chat().id(), message.from().id());
                }
            }
        }
    }

    private void handlePhoto(ConversationSession session, TelegramMessage message) {
        Long chatId = message.chat().id();
        String fileId = getLargestPhotoFileId(message.photo());
        if (session.getState() == ConversationState.ADMIN_ADD_REASON_PHOTO) {
            session = conversationService.put(session, "reasonPhotoFileId", fileId);
            session = conversationService.setState(session, ConversationState.ADMIN_ADD_TOTAL_AMOUNT);
            sendAddStepPrompt(chatId, session);
            return;
        }
        if (session.getState() == ConversationState.USER_PAYMENT_RECEIPT) {
            AppUser user = userService.getByTelegramUserId(message.from().id());
            Long debtId = Long.parseLong(session.getPayload().get("selectedDebtId"));
            if (paymentService.hasPendingPayment(user.getId(), debtId)) {
                conversationService.reset(session);
                showPendingPaymentWaitMessage(chatId, user, debtId);
                return;
            }
            BigDecimal amount = new BigDecimal(session.getPayload().get("paymentAmount"));
            BankAccountDto account = selectedBankAccount(session);
            String receiptCaption = buildPaymentReceiptCaption(account, message.caption());
            paymentService.createPendingPayment(user, debtId, amount, fileId, receiptCaption);
            conversationService.reset(session);
            telegramBotApiClient.sendText(chatId, "Chekingiz qabul qilindi va admin tasdig'iga yuborildi.", keyboardFactory.userMainMenu());
            return;
        }
        telegramBotApiClient.sendText(chatId, "Hozircha bu joyda rasm kutilmayapti.", keyboardFactory.backCancel());
    }

    private void handlePhoneBinding(ConversationSession session, TelegramMessage message) {
        if (message.contact() != null && message.contact().userId() != null
                && !message.contact().userId().equals(message.from().id())) {
            throw new BusinessException("Iltimos, o'zingizning telefon raqamingizni yuboring.");
        }
        String phone = message.contact() != null ? message.contact().phoneNumber() : message.text();
        if (adminService.canBindAdminPhone(phone)) {
            adminService.bindAdmin(phone, message.from().id(), message.chat().id(), message.from().displayName());
            session = conversationService.setActorType(session, SessionActorType.ADMIN);
            conversationService.reset(session);
            telegramBotApiClient.sendText(message.chat().id(), "Telefon qabul qilindi.", keyboardFactory.removeReplyKeyboard());
            telegramBotApiClient.sendText(message.chat().id(), "Admin profil muvaffaqiyatli biriktirildi.", adminMainMenu(message.from().id()));
            return;
        }

        if (userService.canBindUserPhone(phone)) {
            userService.bindUser(phone, message.from().id(), message.chat().id());
            session = conversationService.setActorType(session, SessionActorType.USER);
            conversationService.reset(session);
            telegramBotApiClient.sendText(message.chat().id(), "Telefon qabul qilindi.", keyboardFactory.removeReplyKeyboard());
            telegramBotApiClient.sendText(message.chat().id(), "Profilingiz muvaffaqiyatli biriktirildi.", keyboardFactory.userMainMenu());
            return;
        }

        conversationService.setActorType(session, SessionActorType.GUEST);
        conversationService.setState(session, ConversationState.WAITING_CONTACT);
        telegramBotApiClient.sendText(
                message.chat().id(),
                """
                Bu raqam hozircha tizimda topilmadi.

                Agar siz bot egasi yoki xodim bo'lsangiz:
                owner sizning raqamingizni admin sifatida ruxsatlangan ro'yxatga qo'shishi kerak.

                Agar siz qarzdor bo'lsangiz:
                avval admin sizni qarzdor sifatida tizimga kiritishi kerak.

                Telefon raqamingizni qayta yuborishingiz mumkin.
                """,
                keyboardFactory.requestOwnPhoneKeyboard()
        );
    }

    private void handleAdminTextState(ConversationSession session, Long chatId, String text) {
        text = text == null ? "" : text.trim();
        switch (session.getState()) {
            case ADMIN_QUICK_ADD_NAME -> {
                if (text.isBlank()) {
                    throw new BusinessException("Ism bo'sh bo'lmasin.");
                }
                session = conversationService.put(session, "firstName", text);
                session = conversationService.setState(session, ConversationState.ADMIN_QUICK_ADD_PHONE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_QUICK_ADD_PHONE -> {
                session = conversationService.put(session, "phoneNumber", PhoneNumberUtils.normalize(text));
                session = conversationService.setState(session, ConversationState.ADMIN_QUICK_ADD_TOTAL_AMOUNT);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_QUICK_ADD_TOTAL_AMOUNT -> {
                BigDecimal amount = InputParser.parseAmount(text);
                session = conversationService.put(session, "totalAmount", amount.toPlainString());
                session = conversationService.setState(session, ConversationState.ADMIN_QUICK_ADD_CONFIRM);
                showQuickAddSummary(chatId, session);
            }
            case ADMIN_ADD_FIRST_NAME -> {
                session = conversationService.put(session, "firstName", text);
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_LAST_NAME);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_LAST_NAME -> {
                session = conversationService.put(session, "lastName", text);
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_MIDDLE_NAME);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_MIDDLE_NAME -> {
                session = conversationService.put(session, "middleName", "-".equals(text) ? "" : text);
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_AGE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_AGE -> {
                Integer age = InputParser.parseInteger(text, "Yosh");
                session = conversationService.put(session, "age", age.toString());
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_PHONE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_PHONE -> {
                session = conversationService.put(session, "phoneNumber", PhoneNumberUtils.normalize(text));
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_ADDRESS);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_ADDRESS -> {
                session = conversationService.put(session, "address", text);
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_DATE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_DATE -> {
                session = conversationService.put(session, "debtDate", InputParser.parseDate(text).toString());
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_REASON);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_REASON -> {
                session = conversationService.put(session, "reasonText", text);
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_REASON_PHOTO);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_REASON_PHOTO -> {
                if ("-".equals(text)) {
                    session = conversationService.remove(session, "reasonPhotoFileId");
                    session = conversationService.setState(session, ConversationState.ADMIN_ADD_TOTAL_AMOUNT);
                    sendAddStepPrompt(chatId, session);
                } else {
                    throw new BusinessException("Iltimos, rasm yuboring yoki O'tkazib yuborish tugmasidan foydalaning.");
                }
            }
            case ADMIN_ADD_TOTAL_AMOUNT -> {
                BigDecimal amount = InputParser.parseAmount(text);
                session = conversationService.put(session, "totalAmount", amount.toPlainString());
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_DUE_DATE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_DUE_DATE -> {
                session = conversationService.put(session, "dueDate", InputParser.parseDate(text).toString());
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_NOTE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_NOTE -> {
                session = conversationService.put(session, "note", "-".equals(text) ? "" : text);
                session = conversationService.setState(session, ConversationState.ADMIN_ADD_CONFIRM);
                showFullAddSummary(chatId, session);
            }
            case ADMIN_FILTER_MIN_AMOUNT -> {
                session = conversationService.put(session, "filterMinAmount", InputParser.parseAmount(text).toPlainString());
                session = conversationService.setState(session, ConversationState.IDLE);
                showFilteredDebts(chatId, session, 0);
            }
            case ADMIN_PAYMENT_LOOKUP_MODE -> telegramBotApiClient.sendText(chatId, "Iltimos, qidirish usulini tugmalar orqali tanlang.", paymentLookupModeKeyboard());
            case ADMIN_PAYMENT_LOOKUP_PHONE -> {
                Debt debt = debtService.getActiveDebtByPhone(text);
                session = conversationService.put(session, "paymentLookupMode", "phone");
                session = conversationService.put(session, "paymentLookupPhone", PhoneNumberUtils.normalize(text));
                session = conversationService.put(session, "selectedDebtId", debt.getId().toString());
                session = conversationService.setState(session, ConversationState.ADMIN_PAYMENT_DECISION);
                showManualPaymentDecision(chatId, debt);
            }
            case ADMIN_PAYMENT_LOOKUP_NAME -> {
                session = conversationService.put(session, "paymentLookupMode", "name");
                session = conversationService.put(session, "paymentLookupQuery", text.trim());
                session = conversationService.put(session, "paymentLookupPage", "0");
                session = conversationService.remove(session, "selectedDebtId");
                showManualPaymentSearchResults(chatId, session, 0);
            }
            case ADMIN_PAYMENT_PARTIAL_AMOUNT -> {
                BigDecimal amount = InputParser.parseAmount(text);
                processPartialApprovalOrManualPayment(session, chatId, amount);
            }
            case ADMIN_DELETE_LOOKUP_PHONE -> {
                UserDashboardDto dashboard = userService.getDashboardByPhone(text);
                session = conversationService.put(session, "deletePhone", PhoneNumberUtils.normalize(text));
                session = conversationService.setState(session, ConversationState.ADMIN_DELETE_CONFIRM);
                telegramBotApiClient.sendText(
                        chatId,
                        dashboard.fullName() + " foydalanuvchisini butunlay o'chirmoqchimisiz?",
                        keyboardFactory.yesNo("admin:delete:confirm", "menu:main")
                );
            }
            case ADMIN_BANK_NAME -> {
                session = conversationService.put(session, "bankName", text);
                session = conversationService.setState(session, ConversationState.ADMIN_BANK_HOLDER);
                telegramBotApiClient.sendText(chatId, "Karta egasi ismini kiriting.", keyboardFactory.backCancel());
            }
            case ADMIN_BANK_HOLDER -> {
                session = conversationService.put(session, "holderName", text);
                session = conversationService.setState(session, ConversationState.ADMIN_BANK_CARD);
                telegramBotApiClient.sendText(chatId, "Karta raqamini kiriting.", keyboardFactory.backCancel());
            }
            case ADMIN_BANK_CARD -> {
                session = conversationService.put(session, "cardNumber", text);
                session = conversationService.setState(session, ConversationState.ADMIN_BANK_NOTE);
                telegramBotApiClient.sendText(chatId, "Qo'shimcha izoh kiriting. Bo'lmasa `-` yozing.", keyboardFactory.backCancel());
            }
            case ADMIN_BANK_NOTE -> {
                session = conversationService.put(session, "bankNote", "-".equals(text) ? "" : text);
                Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
                bankAccountService.create(
                        new BankAccountCreateRequest(
                                session.getPayload().get("bankName"),
                                session.getPayload().get("holderName"),
                                session.getPayload().get("cardNumber"),
                                session.getPayload().get("bankNote")
                        ),
                        admin
                );
                conversationService.reset(session);
                telegramBotApiClient.sendText(chatId, "Bank karta ma'lumotlari saqlandi.", adminMainMenu(session.getTelegramUserId()));
            }
            case ADMIN_SEARCH_QUERY -> {
                session = conversationService.put(session, "searchQuery", text);
                session = conversationService.setState(session, ConversationState.IDLE);
                showSearchResults(chatId, session, 0);
            }
            default -> sendAdminMenu(chatId, session.getTelegramUserId());
        }
    }

    private void handleUserTextState(ConversationSession session, Long chatId, Long telegramUserId, String text) {
        if (session.getState() != ConversationState.USER_PAYMENT_AMOUNT) {
            sendUserMenu(chatId);
            return;
        }
        BigDecimal amount = InputParser.parseAmount(text);
        Long debtId = Long.parseLong(session.getPayload().get("selectedDebtId"));
        Debt debt = debtService.findDebt(debtId);
        if (amount.compareTo(BigDecimal.ZERO) <= 0 || amount.compareTo(debtService.getRemainingAmount(debt)) > 0) {
            throw new BusinessException("To'lov summasi qolgan qarz oralig'ida bo'lishi kerak.");
        }
        session = conversationService.put(session, "paymentAmount", amount.toPlainString());
        session = conversationService.setState(session, ConversationState.USER_PAYMENT_RECEIPT);
        BankAccountDto account = selectedBankAccount(session);
        telegramBotApiClient.sendText(
                chatId,
                """
                To'lov summasi qabul qilindi.

                Tanlangan karta: %s
                Karta raqami: %s
                To'lov summasi: %s

                Endi shu kartaga to'lov qilib, chek rasmini yuboring.
                """.formatted(
                        account.bankName() + " | " + account.holderName(),
                        formatCardNumber(account.cardNumber()),
                        MoneyFormatter.format(amount)
                ),
                keyboardFactory.backCancel()
        );
    }

    private void handleCallback(TelegramCallbackQuery callbackQuery) {
        if (callbackQuery.message() == null || callbackQuery.message().chat() == null || callbackQuery.from() == null) {
            return;
        }

        telegramBotApiClient.answerCallback(callbackQuery.id(), "Qabul qilindi");
        Long chatId = callbackQuery.message().chat().id();
        ConversationSession session = conversationService.getOrCreate(callbackQuery.from().id(), chatId);
        session = syncActorType(session, callbackQuery.from().id());
        String data = callbackQuery.data();

        if ("menu:main".equals(data)) {
            handleStart(session, chatId, callbackQuery.from().id());
            return;
        }
        if ("nav:cancel".equals(data)) {
            conversationService.reset(session);
            showMainMenu(chatId, session);
            return;
        }
        if ("nav:back".equals(data)) {
            handleBack(session, chatId);
            return;
        }
        if ("admin:add".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            conversationService.setState(session, ConversationState.ADMIN_ADD_MODE);
            telegramBotApiClient.sendText(chatId, "Qarzdor qo'shish turini tanlang.", addModeKeyboard());
            return;
        }
        if ("admin:add:confirm".equals(data)) {
            ensureAdmin(session);
            Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
            boolean editFlow = isEditAdd(session);
            boolean quickFlow = isQuickAdd(session);
            DebtorDetailDto detail = quickFlow
                    ? debtService.createQuickDebtor(buildQuickDebtorRequest(session.getPayload()), admin)
                    : editFlow
                    ? debtService.updateDebtor(Long.parseLong(session.getPayload().get("editDebtId")), buildDebtorRequest(session.getPayload()), admin)
                    : debtService.createDebtor(buildDebtorRequest(session.getPayload()), admin);
            conversationService.reset(session);
            telegramBotApiClient.sendText(
                    chatId,
                    (editFlow ? "Qarzdor ma'lumotlari yangilandi.\n\n" : "Yangi qarzdor qo'shildi.\n\n") + debtorDetailText(detail),
                    quickFlow ? quickCreatedKeyboard(detail.debtId()) : adminMainMenu(session.getTelegramUserId())
            );
            return;
        }
        if ("admin:export".equals(data)) {
            ensureAdmin(session);
            telegramBotApiClient.sendText(chatId, "Hisobotlar bo'limi. Kerakli formatni tanlang.", exportOptionsKeyboard());
            return;
        }
        if ("admin:add".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            conversationService.setState(session, ConversationState.ADMIN_ADD_MODE);
            telegramBotApiClient.sendText(chatId, "РІС›вЂў Qarzdor qo'shish turini tanlang.", addModeKeyboard());
            return;
        }
        if ("admin:add:quick".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            session = conversationService.put(session, "addMode", "quick");
            session = conversationService.setState(session, ConversationState.ADMIN_QUICK_ADD_NAME);
            sendAddStepPrompt(chatId, session);
            return;
        }
        if ("admin:add:full".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            session = conversationService.put(session, "addMode", "full");
            session = conversationService.setState(session, ConversationState.ADMIN_ADD_FIRST_NAME);
            sendAddStepPrompt(chatId, session);
            return;
        }
        if (data.startsWith("admin:edit:")) {
            ensureAdmin(session);
            conversationService.reset(session);
            preloadFullEditPayload(session, parseLastNumber(data));
            session = conversationService.put(session, "addMode", "edit");
            session = conversationService.setState(session, ConversationState.ADMIN_ADD_FIRST_NAME);
            sendAddStepPrompt(chatId, session);
            return;
        }
        if ("admin:add:skipphoto".equals(data)) {
            ensureAdmin(session);
            conversationService.setState(session, ConversationState.ADMIN_ADD_TOTAL_AMOUNT);
            sendAddStepPrompt(chatId, session);
            return;
        }
        if ("admin:add:confirm".equals(data)) {
            ensureAdmin(session);
            Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
            boolean editFlow = isEditAdd(session);
            boolean quickFlow = isQuickAdd(session);
            DebtorDetailDto detail = quickFlow
                    ? debtService.createQuickDebtor(buildQuickDebtorRequest(session.getPayload()), admin)
                    : editFlow
                    ? debtService.updateDebtor(Long.parseLong(session.getPayload().get("editDebtId")), buildDebtorRequest(session.getPayload()), admin)
                    : debtService.createDebtor(buildDebtorRequest(session.getPayload()), admin);
            conversationService.reset(session);
            telegramBotApiClient.sendText(
                    chatId,
                    (editFlow ? "Р Р†РЎС™Р РЏР С—РЎвЂР РЏ Qarzdor ma'lumotlari yangilandi.\n\n" : "Р Р†РЎС™РІР‚В¦ Yangi qarzdor qo'shildi.\n\n") + debtorDetailText(detail),
                    quickFlow ? quickCreatedKeyboard(detail.debtId()) : adminMainMenu(session.getTelegramUserId())
            );
            return;
        }
        if ("admin:stats".equals(data)) {
            ensureAdmin(session);
            showAdminStats(chatId);
            return;
        }
        if ("admin:filter".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            conversationService.setState(session, ConversationState.ADMIN_FILTER_MIN_AMOUNT);
            telegramBotApiClient.sendText(chatId, "Minimal summani kiriting. Masalan: 100000", keyboardFactory.backCancel());
            return;
        }
        if ("admin:update".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_MODE);
            telegramBotApiClient.sendText(chatId, "Qidirish usulini tanlang.", paymentLookupModeKeyboard());
            return;
        }
        if ("admin:update:lookup:phone".equals(data)) {
            ensureAdmin(session);
            session = conversationService.reset(session);
            session = conversationService.put(session, "paymentLookupMode", "phone");
            session = conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_PHONE);
            telegramBotApiClient.sendText(
                    chatId,
                    "Telefon raqamni kiriting.\nMasalan: +998935017234, 998935017234 yoki 935017234",
                    keyboardFactory.backCancel()
            );
            return;
        }
        if ("admin:update:lookup:name".equals(data)) {
            ensureAdmin(session);
            session = conversationService.reset(session);
            session = conversationService.put(session, "paymentLookupMode", "name");
            session = conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_NAME);
            telegramBotApiClient.sendText(chatId, "Ism yoki familiyani kiriting.", keyboardFactory.backCancel());
            return;
        }
        if (data.startsWith("admin:update:search:page:")) {
            ensureAdmin(session);
            session = conversationService.put(session, "paymentLookupMode", "name");
            session = conversationService.put(session, "paymentLookupPage", String.valueOf(parseLastInt(data)));
            session = conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_NAME);
            showManualPaymentSearchResults(chatId, session, parseLastInt(data));
            return;
        }
        if (data.startsWith("admin:update:select:")) {
            ensureAdmin(session);
            Long debtId = parseLastNumber(data);
            Debt debt = debtService.findDebt(debtId);
            if (debt.getStatus() == DebtStatus.PAID) {
                throw new BusinessException("Bu qarz allaqachon yopilgan.");
            }
            session = conversationService.put(session, "selectedDebtId", debtId.toString());
            session = conversationService.setState(session, ConversationState.ADMIN_PAYMENT_DECISION);
            showManualPaymentDecision(chatId, debt);
            return;
        }
        if ("admin:update:full".equals(data)) {
            ensureAdmin(session);
            Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
            Long selectedDebtId = payloadLong(session, "selectedDebtId");
            if (selectedDebtId == null) {
                throw new BusinessException("Avval qarzdorni tanlang.");
            }
            DebtorDetailDto detail = debtService.updateDebtById(selectedDebtId, true, null, admin);
            conversationService.reset(session);
            telegramBotApiClient.sendText(chatId, "Qarz to'liq yopildi.\n\n" + debtorDetailText(detail), adminMainMenu(session.getTelegramUserId()));
            return;
        }
        if ("admin:update:partial".equals(data)) {
            ensureAdmin(session);
            conversationService.put(session, "paymentMode", "manual");
            conversationService.setState(session, ConversationState.ADMIN_PAYMENT_PARTIAL_AMOUNT);
            telegramBotApiClient.sendText(chatId, "Qisman to'langan summani kiriting.", keyboardFactory.backCancel());
            return;
        }
        if ("admin:delete".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            conversationService.setState(session, ConversationState.ADMIN_DELETE_LOOKUP_PHONE);
            telegramBotApiClient.sendText(chatId, "O'chirish uchun telefon raqamni kiriting.", keyboardFactory.backCancel());
            return;
        }
        if ("admin:delete:confirm".equals(data)) {
            ensureAdmin(session);
            Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
            debtService.deleteByPhone(session.getPayload().get("deletePhone"), admin);
            conversationService.reset(session);
            telegramBotApiClient.sendText(chatId, "Qarzdor muvaffaqiyatli o'chirildi.", adminMainMenu(session.getTelegramUserId()));
            return;
        }
        if ("admin:bank:list".equals(data)) {
            ensureAdmin(session);
            showBankAccounts(chatId, true);
            return;
        }
        if ("admin:bank:add".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            conversationService.setState(session, ConversationState.ADMIN_BANK_NAME);
            telegramBotApiClient.sendText(chatId, "Bank nomini kiriting.", keyboardFactory.backCancel());
            return;
        }
        if ("admin:search".equals(data)) {
            ensureAdmin(session);
            conversationService.reset(session);
            conversationService.setState(session, ConversationState.ADMIN_SEARCH_QUERY);
            telegramBotApiClient.sendText(chatId, "Ism yoki telefon bo'yicha qidiruv so'zini kiriting.", keyboardFactory.backCancel());
            return;
        }
        if ("admin:export".equals(data)) {
            ensureAdmin(session);
            telegramBotApiClient.sendText(chatId, "СЂСџвЂњвЂ Hisobotlar bo'limi. Kerakli formatni tanlang.", exportOptionsKeyboard());
            return;
        }
        if ("admin:export:excel".equals(data)) {
            ensureAdmin(session);
            ExportedFile file = debtExportService.exportExcel(debtService.findAllForExport());
            telegramBotApiClient.sendDocument(chatId, file.filename(), file.bytes(), "Excel hisobot");
            return;
        }
        if ("admin:export:pdf".equals(data)) {
            ensureAdmin(session);
            ExportedFile file = debtExportService.exportPdf(debtService.findAllForExport());
            telegramBotApiClient.sendDocument(chatId, file.filename(), file.bytes(), "PDF hisobot");
            return;
        }
        if ("admin:list:pdf".equals(data)) {
            ensureAdmin(session);
            ExportedFile file = debtExportService.exportPdf(debtService.findAllForExport());
            telegramBotApiClient.sendDocument(chatId, file.filename(), file.bytes(), "Faol qarzdorlar ro'yxati");
            return;
        }
        if ("user:dashboard".equals(data)) {
            ensureUser(session);
            showUserDashboard(chatId, callbackQuery.from().id());
            return;
        }
        if ("user:due".equals(data)) {
            ensureUser(session);
            showDueInfo(chatId, callbackQuery.from().id());
            return;
        }
        if ("user:payment".equals(data)) {
            ensureUser(session);
            showUserPaymentSelection(session, chatId, callbackQuery.from().id());
            return;
        }
        if ("user:history".equals(data)) {
            ensureUser(session);
            showPaymentHistory(chatId, callbackQuery.from().id());
            return;
        }
        if ("user:accounts".equals(data)) {
            ensureUser(session);
            showBankAccounts(chatId, false);
            return;
        }
        if (data.startsWith("admin:list:")) {
            ensureAdmin(session);
            showDebtList(chatId, parseLastInt(data));
            return;
        }
        if (data.startsWith("admin:detail:delete:confirm:")) {
            ensureAdmin(session);
            Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
            debtService.deleteByDebtId(parseLastNumber(data), admin);
            conversationService.reset(session);
            telegramBotApiClient.sendText(chatId, "Qarzdor muvaffaqiyatli o'chirildi.", adminMainMenu(session.getTelegramUserId()));
            return;
        }
        if (data.startsWith("admin:detail:delete:")) {
            ensureAdmin(session);
            showDebtDeleteConfirmation(chatId, parseLastNumber(data));
            return;
        }
        if (data.startsWith("admin:detail:")) {
            ensureAdmin(session);
            showDebtDetail(chatId, parseLastNumber(data));
            return;
        }
        if (data.startsWith("admin:filter:page:")) {
            ensureAdmin(session);
            showFilteredDebts(chatId, session, parseLastInt(data));
            return;
        }
        if (data.startsWith("admin:payments:")) {
            ensureAdmin(session);
            showPendingPayments(chatId, session.getTelegramUserId(), parseLastInt(data));
            return;
        }
        if (data.startsWith("admin:receipt:view:")) {
            ensureAdmin(session);
            showPendingPaymentDetail(chatId, session.getTelegramUserId(), parseLastNumber(data));
            return;
        }
        if (data.startsWith("admin:receipt:full:")) {
            ensureAdmin(session);
            Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
            PendingPaymentDto dto = paymentService.approvePayment(
                    new PaymentApprovalRequest(parseLastNumber(data), true, null, "Telegram bot orqali to'liq tasdiqlandi"),
                    admin
            );
            conversationService.reset(session);
            if (dto.paymentStatus() == PaymentStatus.REJECTED) {
                telegramBotApiClient.sendText(
                        chatId,
                        "Bu chek eski bo'lib qolgan edi. Qarz allaqachon yopilganligi sabab arxivlandi.",
                        adminMainMenu(session.getTelegramUserId())
                );
            } else {
                telegramBotApiClient.sendText(chatId, "Chek to'liq tasdiqlandi.\nTo'lov ID: " + dto.paymentId(), adminMainMenu(session.getTelegramUserId()));
            }
            return;
        }
        if (data.startsWith("admin:receipt:partial:")) {
            ensureAdmin(session);
            conversationService.put(session, "paymentMode", "receipt");
            conversationService.put(session, "selectedPaymentId", parseLastNumber(data).toString());
            conversationService.setState(session, ConversationState.ADMIN_PAYMENT_PARTIAL_AMOUNT);
            telegramBotApiClient.sendText(chatId, "Tasdiqlanadigan summani kiriting.", keyboardFactory.backCancel());
            return;
        }
        if (data.startsWith("admin:search:page:")) {
            ensureAdmin(session);
            showSearchResults(chatId, session, parseLastInt(data));
            return;
        }
        if (data.startsWith("admin:deadlines:")) {
            ensureAdmin(session);
            showDeadlinePage(chatId, parseLastInt(data));
            return;
        }
        if (data.startsWith("user:payment:select:")) {
            ensureUser(session);
            Long debtId = parseLastNumber(data);
            AppUser user = userService.getByTelegramUserId(callbackQuery.from().id());
            if (paymentService.hasPendingPayment(user.getId(), debtId)) {
                conversationService.reset(session);
                showPendingPaymentWaitMessage(chatId, user, debtId);
                return;
            }
            session = conversationService.put(session, "selectedDebtId", debtId.toString());
            session = conversationService.remove(session, "selectedBankAccountId");
            session = conversationService.remove(session, "paymentAmount");
            showUserBankAccountSelection(chatId, session, debtId);
            return;
        }
        if (data.startsWith("user:payment:notify:")) {
            ensureUser(session);
            AppUser user = userService.getByTelegramUserId(callbackQuery.from().id());
            Long debtId = parseLastNumber(data);
            paymentService.notifyAdminsAboutPendingPayment(user, debtId);
            telegramBotApiClient.sendText(
                    chatId,
                    "Adminlarga eslatma yuborildi. Iltimos, tasdiqlashni kuting.",
                    pendingPaymentWaitKeyboard(debtId)
            );
            return;
        }
        if (data.startsWith("user:payment:account:")) {
            ensureUser(session);
            Long accountId = parseLastNumber(data);
            session = conversationService.put(session, "selectedBankAccountId", accountId.toString());
            session = conversationService.remove(session, "paymentAmount");
            session = conversationService.setState(session, ConversationState.USER_PAYMENT_AMOUNT);
            sendUserPaymentAmountPrompt(chatId, session);
            return;
        }

        telegramBotApiClient.sendText(chatId, "Noma'lum buyruq.", mainKeyboard(session));
    }

    private void handleBack(ConversationSession session, Long chatId) {
        if (session.getState() == ConversationState.ADMIN_QUICK_ADD_NAME) {
            conversationService.setState(session, ConversationState.ADMIN_ADD_MODE);
            telegramBotApiClient.sendText(chatId, "Qarzdor qo'shish turini tanlang.", addModeKeyboard());
            return;
        }
        switch (session.getState()) {
            case ADMIN_ADD_MODE, ADMIN_FILTER_MIN_AMOUNT, ADMIN_PAYMENT_LOOKUP_MODE,
                    ADMIN_DELETE_LOOKUP_PHONE, ADMIN_BANK_NAME, ADMIN_SEARCH_QUERY -> {
                conversationService.reset(session);
                sendAdminMenu(chatId, session.getTelegramUserId());
            }
            case ADMIN_PAYMENT_LOOKUP_PHONE, ADMIN_PAYMENT_LOOKUP_NAME -> {
                conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_MODE);
                telegramBotApiClient.sendText(chatId, "Qidirish usulini tanlang.", paymentLookupModeKeyboard());
            }
            case ADMIN_ADD_FIRST_NAME -> {
                if (isEditAdd(session) && session.getPayload().get("editDebtId") != null) {
                    conversationService.reset(session);
                    showDebtDetail(chatId, Long.parseLong(session.getPayload().get("editDebtId")));
                } else {
                    conversationService.reset(session);
                    sendAdminMenu(chatId, session.getTelegramUserId());
                }
            }
            case ADMIN_QUICK_ADD_NAME -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_MODE);
                telegramBotApiClient.sendText(chatId, "РІС›вЂў Qarzdor qo'shish turini tanlang.", addModeKeyboard());
            }
            case ADMIN_QUICK_ADD_PHONE -> {
                conversationService.setState(session, ConversationState.ADMIN_QUICK_ADD_NAME);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_QUICK_ADD_TOTAL_AMOUNT -> {
                conversationService.setState(session, ConversationState.ADMIN_QUICK_ADD_PHONE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_QUICK_ADD_CONFIRM -> {
                conversationService.setState(session, ConversationState.ADMIN_QUICK_ADD_TOTAL_AMOUNT);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_LAST_NAME -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_FIRST_NAME);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_MIDDLE_NAME -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_LAST_NAME);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_AGE -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_MIDDLE_NAME);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_PHONE -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_AGE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_ADDRESS -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_PHONE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_DATE -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_ADDRESS);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_REASON -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_DATE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_REASON_PHOTO -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_REASON);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_TOTAL_AMOUNT -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_REASON_PHOTO);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_DUE_DATE -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_TOTAL_AMOUNT);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_NOTE -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_DUE_DATE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_ADD_CONFIRM -> {
                conversationService.setState(session, ConversationState.ADMIN_ADD_NOTE);
                sendAddStepPrompt(chatId, session);
            }
            case ADMIN_PAYMENT_DECISION -> {
                String lookupMode = session.getPayload().get("paymentLookupMode");
                if ("name".equals(lookupMode) && session.getPayload().get("paymentLookupQuery") != null) {
                    int page = session.getPayload().get("paymentLookupPage") == null ? 0 : Integer.parseInt(session.getPayload().get("paymentLookupPage"));
                    conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_NAME);
                    showManualPaymentSearchResults(chatId, session, page);
                } else {
                    conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_PHONE);
                    telegramBotApiClient.sendText(
                            chatId,
                            "Telefon raqamni kiriting.\nMasalan: +998935017234, 998935017234 yoki 935017234",
                            keyboardFactory.backCancel()
                    );
                }
            }
            case ADMIN_PAYMENT_PARTIAL_AMOUNT -> handlePartialBack(session, chatId);
            case ADMIN_DELETE_CONFIRM -> {
                conversationService.setState(session, ConversationState.ADMIN_DELETE_LOOKUP_PHONE);
                telegramBotApiClient.sendText(chatId, "O'chirish uchun telefon raqamni kiriting.", keyboardFactory.backCancel());
            }
            case ADMIN_BANK_HOLDER -> {
                conversationService.setState(session, ConversationState.ADMIN_BANK_NAME);
                telegramBotApiClient.sendText(chatId, "Bank nomini kiriting.", keyboardFactory.backCancel());
            }
            case ADMIN_BANK_CARD -> {
                conversationService.setState(session, ConversationState.ADMIN_BANK_HOLDER);
                telegramBotApiClient.sendText(chatId, "Karta egasi ismini kiriting.", keyboardFactory.backCancel());
            }
            case ADMIN_BANK_NOTE -> {
                conversationService.setState(session, ConversationState.ADMIN_BANK_CARD);
                telegramBotApiClient.sendText(chatId, "Karta raqamini kiriting.", keyboardFactory.backCancel());
            }
            case USER_PAYMENT_SELECT_DEBT -> {
                conversationService.reset(session);
                sendUserMenu(chatId);
            }
            case USER_PAYMENT_SELECT_ACCOUNT -> {
                showUserPaymentSelection(session, chatId, session.getTelegramUserId());
            }
            case USER_PAYMENT_AMOUNT -> {
                Long debtId = payloadLong(session, "selectedDebtId");
                if (debtId == null) {
                    showUserPaymentSelection(session, chatId, session.getTelegramUserId());
                } else {
                    showUserBankAccountSelection(chatId, session, debtId);
                }
            }
            case USER_PAYMENT_RECEIPT -> {
                conversationService.setState(session, ConversationState.USER_PAYMENT_AMOUNT);
                sendUserPaymentAmountPrompt(chatId, session);
            }
            default -> showMainMenu(chatId, session);
        }
    }

    private void handlePartialBack(ConversationSession session, Long chatId) {
        String paymentMode = session.getPayload().get("paymentMode");
        if ("receipt".equals(paymentMode) && session.getPayload().get("selectedPaymentId") != null) {
            conversationService.setState(session, ConversationState.IDLE);
            showPendingPaymentDetail(chatId, session.getTelegramUserId(), Long.parseLong(session.getPayload().get("selectedPaymentId")));
            return;
        }
        if ("manual".equals(paymentMode) && session.getPayload().get("selectedDebtId") != null) {
            conversationService.setState(session, ConversationState.ADMIN_PAYMENT_DECISION);
            showManualPaymentDecision(chatId, debtService.findDebt(Long.parseLong(session.getPayload().get("selectedDebtId"))));
            return;
        }
        conversationService.reset(session);
        sendAdminMenu(chatId, session.getTelegramUserId());
    }

    private void processPartialApprovalOrManualPayment(ConversationSession session, Long chatId, BigDecimal amount) {
        Admin admin = adminService.getByTelegramUserId(session.getTelegramUserId());
        String paymentMode = session.getPayload().get("paymentMode");
        if ("receipt".equals(paymentMode)) {
            Long paymentId = Long.parseLong(session.getPayload().get("selectedPaymentId"));
            PendingPaymentDto dto = paymentService.approvePayment(
                    new PaymentApprovalRequest(paymentId, false, amount, "Telegram bot orqali qisman tasdiqlandi"),
                    admin
            );
            conversationService.reset(session);
            if (dto.paymentStatus() == PaymentStatus.REJECTED) {
                telegramBotApiClient.sendText(
                        chatId,
                        "Bu chek eski bo'lib qolgan edi. Qarz allaqachon yopilganligi sabab arxivlandi.",
                        adminMainMenu(session.getTelegramUserId())
                );
            } else {
                telegramBotApiClient.sendText(chatId, "Chek qisman tasdiqlandi.\nYangi status: " + dto.debtStatus(), adminMainMenu(session.getTelegramUserId()));
            }
            return;
        }
        Long selectedDebtId = payloadLong(session, "selectedDebtId");
        if (selectedDebtId == null) {
            throw new BusinessException("Avval qarzdorni tanlang.");
        }
        DebtorDetailDto detail = debtService.updateDebtById(selectedDebtId, false, amount, admin);
        conversationService.reset(session);
        telegramBotApiClient.sendText(chatId, "Qisman to'lov yozildi.\n\n" + debtorDetailText(detail), adminMainMenu(session.getTelegramUserId()));
    }

    private void showQuickAddSummary(Long chatId, ConversationSession session) {
        if (chatId != null) {
            telegramBotApiClient.sendText(
                    chatId,
                    """
                    Tez qo'shishni tasdiqlash

                    Ism: %s
                    Telefon: +%s
                    Qarzdor summa: %s

                    Qolgan ma'lumotlarni keyin Tahrirlash orqali to'ldirishingiz mumkin.
                    """.formatted(
                            valueOrDash(session.getPayload().get("firstName")),
                            valueOrDash(session.getPayload().get("phoneNumber")),
                            MoneyFormatter.format(new BigDecimal(session.getPayload().get("totalAmount")))
                    ),
                    keyboardFactory.yesNo("admin:add:confirm", "nav:back")
            );
            return;
        }
        telegramBotApiClient.sendText(
                chatId,
                """
                РІС™РЋ Tez qo'shishni tasdiqlash

                Ism: %s
                Telefon: +%s
                Qarzdor summa: %s

                Qolgan ma'lumotlarni keyin `Tahrirlash` orqali to'ldirishingiz mumkin.
                """.formatted(
                        valueOrDash(session.getPayload().get("firstName")),
                        valueOrDash(session.getPayload().get("phoneNumber")),
                        MoneyFormatter.format(new BigDecimal(session.getPayload().get("totalAmount")))
                ),
                keyboardFactory.yesNo("admin:add:confirm", "nav:back")
        );
    }

    private void showFullAddSummary(Long chatId, ConversationSession session) {
        if (chatId != null) {
            telegramBotApiClient.sendText(
                    chatId,
                    """
                    %s

                    Ism: %s
                    Familiya: %s
                    Otasining ismi: %s
                    Yosh: %s
                    Telefon: +%s
                    Manzil: %s
                    Sana: %s
                    Sabab: %s
                    Qarz: %s
                    Muddat: %s
                    Izoh: %s
                    """.formatted(
                            isEditAdd(session) ? "Ma'lumotlarni yangilashni tasdiqlang:" : "Ma'lumotlarni tasdiqlang:",
                            valueOrDash(session.getPayload().get("firstName")),
                            valueOrDash(session.getPayload().get("lastName")),
                            valueOrDash(session.getPayload().get("middleName")),
                            valueOrDash(session.getPayload().get("age")),
                            valueOrDash(session.getPayload().get("phoneNumber")),
                            valueOrDash(session.getPayload().get("address")),
                            formatDate(session.getPayload().get("debtDate")),
                            valueOrDash(session.getPayload().get("reasonText")),
                            MoneyFormatter.format(new BigDecimal(session.getPayload().get("totalAmount"))),
                            formatDate(session.getPayload().get("dueDate")),
                            valueOrDash(session.getPayload().get("note"))
                    ),
                    keyboardFactory.yesNo("admin:add:confirm", "nav:back")
            );
            return;
        }
        telegramBotApiClient.sendText(
                chatId,
                """
                %s

                Ism: %s
                Familiya: %s
                Otasining ismi: %s
                Yosh: %s
                Telefon: +%s
                Manzil: %s
                Sana: %s
                Sabab: %s
                Qarz: %s
                Muddat: %s
                Izoh: %s
                """.formatted(
                        isEditAdd(session) ? "РІСљРЏРїС‘РЏ Ma'lumotlarni yangilashni tasdiqlang:" : "СЂСџвЂњвЂ№ Ma'lumotlarni tasdiqlang:",
                        valueOrDash(session.getPayload().get("firstName")),
                        valueOrDash(session.getPayload().get("lastName")),
                        valueOrDash(session.getPayload().get("middleName")),
                        valueOrDash(session.getPayload().get("age")),
                        valueOrDash(session.getPayload().get("phoneNumber")),
                        valueOrDash(session.getPayload().get("address")),
                        formatDate(session.getPayload().get("debtDate")),
                        valueOrDash(session.getPayload().get("reasonText")),
                        MoneyFormatter.format(new BigDecimal(session.getPayload().get("totalAmount"))),
                        formatDate(session.getPayload().get("dueDate")),
                        valueOrDash(session.getPayload().get("note"))
                ),
                keyboardFactory.yesNo("admin:add:confirm", "nav:back")
        );
    }

    private void showDebtList(Long chatId, int page) {
        if (chatId != null) {
            Page<DebtListItemDto> debtPage = debtService.listDebts(page, botProperties.pageSize());
            if (debtPage.isEmpty()) {
                telegramBotApiClient.sendText(chatId, "Faol qarzdorlar ro'yxati bo'sh.", keyboardFactory.adminMainMenu());
                return;
            }
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            for (DebtListItemDto item : debtPage.getContent()) {
                rows.add(keyboardFactory.row(
                        keyboardFactory.button(item.fullName() + " | " + shortMoney(item.remainingAmount()), "admin:detail:" + item.debtId())
                ));
            }
            if (debtPage.hasPrevious() || debtPage.hasNext()) {
                List<InlineKeyboardButton> pagination = new ArrayList<>();
                if (debtPage.hasPrevious()) {
                    pagination.add(keyboardFactory.button("Oldingi", "admin:list:" + (page - 1)));
                }
                if (debtPage.hasNext()) {
                    pagination.add(keyboardFactory.button("Keyingi", "admin:list:" + (page + 1)));
                }
                rows.add(pagination);
            }
            rows.add(keyboardFactory.row(
                    keyboardFactory.button("PDF ro'yxat", "admin:list:pdf"),
                    keyboardFactory.button("Hisobotlar", "admin:export")
            ));
            String webUrl = webListUrl();
            if (webUrl != null) {
                rows.add(keyboardFactory.row(keyboardFactory.urlButton("Veb ko'rish", webUrl)));
            }
            rows.add(keyboardFactory.row(keyboardFactory.button("Menyu", "menu:main")));
            telegramBotApiClient.sendText(
                    chatId,
                    "Faol qarzdorlar ro'yxati. Sahifa " + (page + 1) + "/" + Math.max(1, debtPage.getTotalPages())
                            + "\nTo'liq yopilgan qarzlar bu sahifada ko'rsatilmaydi.",
                    keyboardFactory.withRows(rows)
            );
            return;
        }
        Page<DebtListItemDto> debtPage = debtService.listDebts(page, botProperties.pageSize());
        if (debtPage.isEmpty()) {
            telegramBotApiClient.sendText(chatId, "Faol qarzdorlar ro'yxati bo'sh.", keyboardFactory.adminMainMenu());
            return;
        }
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (DebtListItemDto item : debtPage.getContent()) {
            rows.add(keyboardFactory.row(
                    keyboardFactory.button(item.fullName() + " | " + shortMoney(item.remainingAmount()), "admin:detail:" + item.debtId())
            ));
        }
        if (debtPage.hasPrevious() || debtPage.hasNext()) {
            List<InlineKeyboardButton> pagination = new ArrayList<>();
            if (debtPage.hasPrevious()) {
                pagination.add(keyboardFactory.button("Р Р†Р’В¬РІР‚В¦Р С—РЎвЂР РЏ Oldingi", "admin:list:" + (page - 1)));
            }
            if (debtPage.hasNext()) {
                pagination.add(keyboardFactory.button("Keyingi Р Р†РЎвЂєР Р‹Р С—РЎвЂР РЏ", "admin:list:" + (page + 1)));
            }
            rows.add(pagination);
        }
        rows.add(keyboardFactory.row(
                keyboardFactory.button("РЎР‚РЎСџРІР‚СљРІР‚С› PDF ro'yxat", "admin:list:pdf"),
                keyboardFactory.button("РЎР‚РЎСџРІР‚СљРІР‚В Hisobotlar", "admin:export")
        ));
        String webUrl = webListUrl();
        if (webUrl != null) {
            rows.add(keyboardFactory.row(keyboardFactory.urlButton("РЎР‚РЎСџР Р‰РЎвЂ™ Veb ko'rish", webUrl)));
        }
        rows.add(keyboardFactory.row(keyboardFactory.button("РЎР‚РЎСџР РЏР’В  Menyu", "menu:main")));
        telegramBotApiClient.sendText(
                chatId,
                "Faol qarzdorlar ro'yxati. Sahifa " + (page + 1) + "/" + Math.max(1, debtPage.getTotalPages())
                        + "\nTo'liq yopilgan qarzlar bu sahifada ko'rsatilmaydi.",
                keyboardFactory.withRows(rows)
        );
    }

    private void showDebtDetail(Long chatId, Long debtId) {
        if (debtId != null) {
            DebtorDetailDto detail = debtService.getDebtDetail(debtId);
            String text = debtorDetailText(detail);
            if (detail.reasonPhotoFileId() != null && !detail.reasonPhotoFileId().isBlank()) {
                telegramBotApiClient.sendPhoto(chatId, detail.reasonPhotoFileId(), text, debtDetailKeyboard(debtId));
            } else {
                telegramBotApiClient.sendText(chatId, text, debtDetailKeyboard(debtId));
            }
            return;
        }
        DebtorDetailDto detail = debtService.getDebtDetail(debtId);
        String text = debtorDetailText(detail);
        if (detail.reasonPhotoFileId() != null && !detail.reasonPhotoFileId().isBlank()) {
            telegramBotApiClient.sendPhoto(chatId, detail.reasonPhotoFileId(), text, keyboardFactory.withRows(List.of(
                    keyboardFactory.row(keyboardFactory.button("РЎР‚РЎСџРІР‚СљРІР‚в„– Ro'yxat", "admin:list:0"), keyboardFactory.button("РЎР‚РЎСџР РЏР’В  Menu", "menu:main"))
            )));
        } else {
            telegramBotApiClient.sendText(chatId, text, keyboardFactory.withRows(List.of(
                    keyboardFactory.row(keyboardFactory.button("РЎР‚РЎСџРІР‚СљРІР‚в„– Ro'yxat", "admin:list:0"), keyboardFactory.button("РЎР‚РЎСџР РЏР’В  Menu", "menu:main"))
            )));
        }
    }

    private void showAdminStats(Long chatId) {
        AdminStatsDto stats = debtService.getAdminStats();
        telegramBotApiClient.sendText(
                chatId,
                """
                Statistikalar:

                Haftalik qarzlar: %s
                Oylik qarzlar: %s
                Yillik qarzlar: %s
                To'langan summa: %s
                To'lanmagan summa: %s
                To'liq yopgan mijozlar: %d
                Qarzi bor mijozlar: %d
                Qisman to'lagan mijozlar: %d
                """.formatted(
                        MoneyFormatter.format(stats.weeklyDebts()),
                        MoneyFormatter.format(stats.monthlyDebts()),
                        MoneyFormatter.format(stats.yearlyDebts()),
                        MoneyFormatter.format(stats.totalPaidAmount()),
                        MoneyFormatter.format(stats.totalUnpaidAmount()),
                        stats.paidUsersCount(),
                        stats.unpaidUsersCount(),
                        stats.partialUsersCount()
                ),
                keyboardFactory.adminMainMenu()
        );
    }

    private void showFilteredDebts(Long chatId, ConversationSession session, int page) {
        String rawAmount = session.getPayload().get("filterMinAmount");
        if (rawAmount == null) {
            telegramBotApiClient.sendText(chatId, "Avval filter summasini kiriting.", keyboardFactory.adminMainMenu());
            return;
        }
        Page<DebtListItemDto> debtPage = debtService.filterByMinimumAmount(new BigDecimal(rawAmount), page, botProperties.pageSize());
        if (debtPage.isEmpty()) {
            telegramBotApiClient.sendText(chatId, "Bu summadan yuqori qarzdor topilmadi.", keyboardFactory.adminMainMenu());
            return;
        }
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (DebtListItemDto item : debtPage.getContent()) {
            rows.add(keyboardFactory.row(keyboardFactory.button(
                    item.fullName() + " | " + shortMoney(item.totalAmount()),
                    "admin:detail:" + item.debtId()
            )));
        }
        telegramBotApiClient.sendText(
                chatId,
                "Filter natijalari. Min summa: " + shortMoney(new BigDecimal(rawAmount)),
                keyboardFactory.paged(rows, debtPage.hasPrevious() ? page - 1 : null, "admin:filter:page:", debtPage.hasNext() ? page + 1 : null, "admin:filter:page:")
        );
    }

    private void showManualPaymentDecision(Long chatId, Debt debt) {
        if (chatId != null) {
            telegramBotApiClient.sendText(
                    chatId,
                    """
                    Qarzdor topildi:

                    Ism: %s
                    Telefon: %s
                    Umumiy qarz: %s
                    To'langan: %s
                    Qolgan: %s
                    """.formatted(
                            debt.getUser().getFullName(),
                            PhoneNumberUtils.format(debt.getUser().getPhoneNumber()),
                            MoneyFormatter.format(debt.getTotalAmount()),
                            MoneyFormatter.format(debt.getPaidAmount()),
                            MoneyFormatter.format(debtService.getRemainingAmount(debt))
                    ),
                    keyboardFactory.withRows(List.of(
                            keyboardFactory.row(
                                    keyboardFactory.button("To'liq to'landi", "admin:update:full"),
                                    keyboardFactory.button("Qisman to'landi", "admin:update:partial")
                            ),
                            keyboardFactory.row(
                                    keyboardFactory.button("O'chirish", "admin:detail:delete:" + debt.getId())
                            ),
                            keyboardFactory.row(
                                    keyboardFactory.button("Orqaga", "nav:back"),
                                    keyboardFactory.button("Menyu", "menu:main")
                            )
                    ))
            );
            return;
        }
        telegramBotApiClient.sendText(
                chatId,
                """
                Qarzdor topildi:

                Ism: %s
                Telefon: %s
                Umumiy qarz: %s
                To'langan: %s
                Qolgan: %s
                """.formatted(
                        debt.getUser().getFullName(),
                        PhoneNumberUtils.format(debt.getUser().getPhoneNumber()),
                        MoneyFormatter.format(debt.getTotalAmount()),
                        MoneyFormatter.format(debt.getPaidAmount()),
                        MoneyFormatter.format(debtService.getRemainingAmount(debt))
                ),
                keyboardFactory.withRows(List.of(
                        keyboardFactory.row(
                                keyboardFactory.button("Р Р†РЎС™РІР‚В¦ To'liq to'landi", "admin:update:full"),
                                keyboardFactory.button("Р Р†РЎвЂєРІР‚вЂќ Qisman to'landi", "admin:update:partial")
                        ),
                        keyboardFactory.row(keyboardFactory.button("Р Р†Р’В¬РІР‚В¦Р С—РЎвЂР РЏ Orqaga", "nav:back"), keyboardFactory.button("РЎР‚РЎСџР РЏР’В  Menu", "menu:main"))
                ))
        );
    }

    private void showDebtDeleteConfirmation(Long chatId, Long debtId) {
        DebtorDetailDto detail = debtService.getDebtDetail(debtId);
        telegramBotApiClient.sendText(
                chatId,
                """
                Haqiqatan ham quyidagi mijozni to'liq o'chirmoqchimisiz?

                Ism: %s %s
                Telefon: %s
                Qolgan qarz: %s

                Bu amal mijozni va unga tegishli barcha qarzlarni butunlay o'chiradi.
                Bu amalni ortga qaytarib bo'lmaydi.
                """.formatted(
                        detail.firstName(),
                        valueOrDash(detail.lastName()),
                        detail.phoneNumber(),
                        MoneyFormatter.format(detail.remainingAmount())
                ),
                keyboardFactory.yesNo("admin:detail:delete:confirm:" + debtId, "admin:detail:" + debtId)
        );
    }

    private void showManualPaymentSearchResults(Long chatId, ConversationSession session, int page) {
        String query = session.getPayload().get("paymentLookupQuery");
        if (query == null || query.isBlank()) {
            telegramBotApiClient.sendText(chatId, "Avval ism yoki familiyani kiriting.", paymentLookupModeKeyboard());
            return;
        }
        Page<DebtListItemDto> resultPage = debtService.search(query, page, botProperties.pageSize());
        if (resultPage.isEmpty()) {
            telegramBotApiClient.sendText(
                    chatId,
                    "Bu ism bo'yicha aktiv qarzdor topilmadi.\nBoshqa ism kiriting yoki qidirish usulini o'zgartiring.",
                    keyboardFactory.withRows(List.of(
                            keyboardFactory.row(
                                    keyboardFactory.button("Boshqa ism kiritaman", "admin:update:lookup:name"),
                                    keyboardFactory.button("Telefon orqali", "admin:update:lookup:phone")
                            ),
                            keyboardFactory.row(
                                    keyboardFactory.button("Orqaga", "nav:back"),
                                    keyboardFactory.button("Menyu", "menu:main")
                            )
                    ))
            );
            return;
        }
        session = conversationService.put(session, "paymentLookupPage", String.valueOf(page));
        session = conversationService.setState(session, ConversationState.ADMIN_PAYMENT_LOOKUP_NAME);

        StringBuilder builder = new StringBuilder()
                .append("Ism bo'yicha topilgan qarzdorlar:\n")
                .append("Qidiruv: ").append(query).append("\n")
                .append("Sahifa: ").append(page + 1).append("/").append(Math.max(1, resultPage.getTotalPages()))
                .append("\n\n");

        int index = page * botProperties.pageSize() + 1;
        for (DebtListItemDto item : resultPage.getContent()) {
            builder.append(index++).append(". ")
                    .append(item.fullName()).append("\n")
                    .append("Telefon: ").append(item.phoneNumber()).append("\n")
                    .append("Qolgan: ").append(MoneyFormatter.format(item.remainingAmount())).append("\n")
                    .append("Muddat: ").append(item.dueDate().format(DATE_FORMATTER)).append("\n\n");
        }

        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (DebtListItemDto item : resultPage.getContent()) {
            rows.add(keyboardFactory.row(
                    keyboardFactory.button(
                            item.fullName() + " | " + item.phoneNumber() + " | " + shortMoney(item.remainingAmount()),
                            "admin:update:select:" + item.debtId()
                    )
            ));
        }
        if (resultPage.hasPrevious() || resultPage.hasNext()) {
            List<InlineKeyboardButton> pagination = new ArrayList<>();
            if (resultPage.hasPrevious()) {
                pagination.add(keyboardFactory.button("Oldingi", "admin:update:search:page:" + (page - 1)));
            }
            if (resultPage.hasNext()) {
                pagination.add(keyboardFactory.button("Keyingi", "admin:update:search:page:" + (page + 1)));
            }
            rows.add(pagination);
        }
        rows.add(keyboardFactory.row(
                keyboardFactory.button("Boshqa ism", "admin:update:lookup:name"),
                keyboardFactory.button("Telefon orqali", "admin:update:lookup:phone")
        ));
        rows.add(keyboardFactory.row(
                keyboardFactory.button("Orqaga", "nav:back"),
                keyboardFactory.button("Menyu", "menu:main")
        ));
        telegramBotApiClient.sendText(chatId, builder.toString(), keyboardFactory.withRows(rows));
    }

    private InlineKeyboardMarkup paymentLookupModeKeyboard() {
        return keyboardFactory.withRows(List.of(
                keyboardFactory.row(
                        keyboardFactory.button("Telefon orqali", "admin:update:lookup:phone"),
                        keyboardFactory.button("Ism orqali", "admin:update:lookup:name")
                ),
                keyboardFactory.row(
                        keyboardFactory.button("Orqaga", "nav:back"),
                        keyboardFactory.button("Bekor qilish", "nav:cancel")
                )
        ));
    }

    private void showBankAccounts(Long chatId, boolean adminView) {
        if (chatId != null) {
            List<BankAccountDto> accounts = bankAccountService.getActiveAccounts();
            StringBuilder builder = new StringBuilder("Aktiv to'lov kartalari:\n\n");
            if (accounts.isEmpty()) {
                builder.append("Hozircha karta ma'lumotlari kiritilmagan.");
            } else {
                for (BankAccountDto account : accounts) {
                    builder.append(account.bankName())
                            .append(" | ")
                            .append(account.holderName())
                            .append("\n")
                            .append(formatCardNumber(account.cardNumber()));
                    if (account.note() != null && !account.note().isBlank()) {
                        builder.append("\nIzoh: ").append(account.note());
                    }
                    builder.append("\n\n");
                }
            }
            InlineKeyboardMarkup keyboard = adminView
                    ? keyboardFactory.withRows(List.of(
                            keyboardFactory.row(keyboardFactory.button("Karta qo'shish", "admin:bank:add")),
                            keyboardFactory.row(keyboardFactory.button("Menyu", "menu:main"))
                    ))
                    : keyboardFactory.userMainMenu();
            telegramBotApiClient.sendText(chatId, builder.toString(), keyboard);
            return;
        }
        List<BankAccountDto> accounts = bankAccountService.getActiveAccounts();
        StringBuilder builder = new StringBuilder("Aktiv to'lov kartalari:\n\n");
        if (accounts.isEmpty()) {
            builder.append("Hozircha karta ma'lumotlari kiritilmagan.");
        } else {
            for (BankAccountDto account : accounts) {
                builder.append(account.bankName())
                        .append(" | ")
                        .append(account.holderName())
                        .append("\n")
                        .append(formatCardNumber(account.cardNumber()));
                if (account.note() != null && !account.note().isBlank()) {
                    builder.append("\nIzoh: ").append(account.note());
                }
                builder.append("\n\n");
            }
        }
        InlineKeyboardMarkup keyboard = adminView
                ? keyboardFactory.withRows(List.of(
                        keyboardFactory.row(keyboardFactory.button("Р Р†РЎвЂєРІР‚Сћ Karta qo'shish", "admin:bank:add")),
                        keyboardFactory.row(keyboardFactory.button("РЎР‚РЎСџР РЏР’В  Menu", "menu:main"))
                ))
                : keyboardFactory.userMainMenu();
        telegramBotApiClient.sendText(chatId, builder.toString(), keyboard);
    }

    private void showPendingPayments(Long chatId, Long telegramUserId, int page) {
        adminService.markPendingPaymentsViewed(telegramUserId);
        Page<PendingPaymentDto> pendingPage = paymentService.getPendingPayments(page, botProperties.pageSize());
        if (pendingPage.isEmpty()) {
            telegramBotApiClient.sendText(chatId, "Kutilayotgan cheklar yo'q.", adminMainMenu(telegramUserId));
            return;
        }
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (PendingPaymentDto item : pendingPage.getContent()) {
            rows.add(keyboardFactory.row(keyboardFactory.button(
                    item.fullName() + " | " + shortMoney(item.requestedAmount()),
                    "admin:receipt:view:" + item.paymentId()
            )));
        }
        telegramBotApiClient.sendText(
                chatId,
                "Kutilayotgan cheklar ro'yxati.",
                keyboardFactory.paged(rows, pendingPage.hasPrevious() ? page - 1 : null, "admin:payments:", pendingPage.hasNext() ? page + 1 : null, "admin:payments:")
        );
    }

    private void showPendingPaymentDetail(Long chatId, Long telegramUserId, Long paymentId) {
        adminService.markPendingPaymentsViewed(telegramUserId);
        if (chatId != null) {
            PendingPaymentDto payment = paymentService.getPendingPayment(paymentId);
            String caption = """
                    Chek tekshiruvi:

                    Mijoz: %s
                    Telefon: %s
                    Qarz: %s
                    To'langan: %s
                    So'ralgan to'lov: %s
                    Holat: %s
                    %s""".formatted(
                    payment.fullName(),
                    payment.phoneNumber(),
                    MoneyFormatter.format(payment.debtTotalAmount()),
                    MoneyFormatter.format(payment.debtPaidAmount()),
                    MoneyFormatter.format(payment.requestedAmount()),
                    debtStatusLabel(payment.debtStatus()),
                    paymentInfoBlock(payment.receiptCaption())
            );
            telegramBotApiClient.sendPhoto(chatId, payment.receiptFileId(), caption, keyboardFactory.withRows(List.of(
                    keyboardFactory.row(
                            keyboardFactory.button("To'liq tasdiqlash", "admin:receipt:full:" + payment.paymentId()),
                            keyboardFactory.button("Qisman tasdiqlash", "admin:receipt:partial:" + payment.paymentId())
                    ),
                    keyboardFactory.row(
                            keyboardFactory.button("Cheklar ro'yxati", "admin:payments:0"),
                            keyboardFactory.button("Menyu", "menu:main")
                    )
            )));
            return;
        }
        PendingPaymentDto payment = paymentService.getPendingPayment(paymentId);
        String caption = """
                Chek tekshiruvi:

                Mijoz: %s
                Telefon: %s
                Qarz: %s
                To'langan: %s
                So'ralgan to'lov: %s
                Holat: %s
                %s""".formatted(
                payment.fullName(),
                payment.phoneNumber(),
                MoneyFormatter.format(payment.debtTotalAmount()),
                MoneyFormatter.format(payment.debtPaidAmount()),
                MoneyFormatter.format(payment.requestedAmount()),
                debtStatusLabel(payment.debtStatus()),
                paymentInfoBlock(payment.receiptCaption())
        );
        telegramBotApiClient.sendPhoto(chatId, payment.receiptFileId(), caption, keyboardFactory.withRows(List.of(
                keyboardFactory.row(
                        keyboardFactory.button("Р Р†РЎС™РІР‚В¦ To'liq tasdiqlash", "admin:receipt:full:" + payment.paymentId()),
                        keyboardFactory.button("Р Р†РЎвЂєРІР‚вЂќ Qisman tasdiqlash", "admin:receipt:partial:" + payment.paymentId())
                ),
                keyboardFactory.row(keyboardFactory.button("СЂСџвЂњвЂ№ Cheklar ro'yxati", "admin:payments:0"), keyboardFactory.button("СЂСџРЏВ  Menyu", "menu:main"))
        )));
    }

    private void showSearchResults(Long chatId, ConversationSession session, int page) {
        String query = session.getPayload().get("searchQuery");
        if (query == null || query.isBlank()) {
            telegramBotApiClient.sendText(chatId, "Avval qidiruv so'zini kiriting.", keyboardFactory.adminMainMenu());
            return;
        }
        Page<DebtListItemDto> searchPage = debtService.search(query, page, botProperties.pageSize());
        if (searchPage.isEmpty()) {
            telegramBotApiClient.sendText(chatId, "Natija topilmadi.", keyboardFactory.adminMainMenu());
            return;
        }
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (DebtListItemDto item : searchPage.getContent()) {
            rows.add(keyboardFactory.row(keyboardFactory.button(item.fullName() + " | " + item.phoneNumber(), "admin:detail:" + item.debtId())));
        }
        telegramBotApiClient.sendText(
                chatId,
                "Qidiruv natijalari: " + query,
                keyboardFactory.paged(rows, searchPage.hasPrevious() ? page - 1 : null, "admin:search:page:", searchPage.hasNext() ? page + 1 : null, "admin:search:page:")
        );
    }

    private void showDeadlinePage(Long chatId, int page) {
        Page<DebtListItemDto> deadlinePage = debtService.upcomingDeadlines(applicationProperties.reminderDaysBefore(), page, botProperties.pageSize());
        if (deadlinePage.isEmpty()) {
            telegramBotApiClient.sendText(chatId, "Yaqin deadline'li qarzdor topilmadi.", keyboardFactory.adminMainMenu());
            return;
        }
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (DebtListItemDto item : deadlinePage.getContent()) {
            rows.add(keyboardFactory.row(keyboardFactory.button(
                    item.fullName() + " | " + item.dueDate().format(DATE_FORMATTER),
                    "admin:detail:" + item.debtId()
            )));
        }
        telegramBotApiClient.sendText(
                chatId,
                "Yaqin deadline'lar (" + applicationProperties.reminderDaysBefore() + " kun ichida)",
                keyboardFactory.paged(rows, deadlinePage.hasPrevious() ? page - 1 : null, "admin:deadlines:", deadlinePage.hasNext() ? page + 1 : null, "admin:deadlines:")
        );
    }

    private void showUserDashboard(Long chatId, Long telegramUserId) {
        UserDashboardDto dashboard = userService.getDashboardByTelegram(telegramUserId);
        StringBuilder builder = new StringBuilder();
        builder.append("Mijoz: ").append(dashboard.fullName()).append("\n")
                .append("Telefon: ").append(dashboard.phoneNumber()).append("\n")
                .append("Umumiy qarz: ").append(MoneyFormatter.format(dashboard.totalDebt())).append("\n")
                .append("To'langan: ").append(MoneyFormatter.format(dashboard.totalPaid())).append("\n")
                .append("Qolgan: ").append(MoneyFormatter.format(dashboard.totalRemaining())).append("\n")
                .append("Status: ").append(debtStatusLabel(dashboard.overallStatus())).append("\n")
                .append("Qolgan kun: ").append(dashboard.daysLeft()).append("\n\n")
                .append(dashboard.motivationText());
        telegramBotApiClient.sendText(chatId, builder.toString(), keyboardFactory.userMainMenu());
    }

    private void showDueInfo(Long chatId, Long telegramUserId) {
        UserDashboardDto dashboard = userService.getDashboardByTelegram(telegramUserId);
        telegramBotApiClient.sendText(
                chatId,
                "Qaytarish muddatigacha: " + dashboard.daysLeft() + " kun.\n\n" + dashboard.motivationText(),
                keyboardFactory.userMainMenu()
        );
    }

    private void showUserBankAccountSelection(Long chatId, ConversationSession session, Long debtId) {
        AppUser user = userService.getByTelegramUserId(session.getTelegramUserId());
        Debt debt = debtService.findDebt(debtId);
        if (!debt.getUser().getId().equals(user.getId())) {
            throw new BusinessException("Tanlangan qarz sizga tegishli emas.");
        }
        if (debt.getStatus() == DebtStatus.PAID) {
            throw new BusinessException("Bu qarz allaqachon yopilgan.");
        }
        if (paymentService.hasPendingPayment(user.getId(), debtId)) {
            conversationService.reset(session);
            showPendingPaymentWaitMessage(chatId, user, debtId);
            return;
        }
        List<BankAccountDto> accounts = bankAccountService.getActiveAccounts();
        if (accounts.isEmpty()) {
            conversationService.reset(session);
            telegramBotApiClient.sendText(
                    chatId,
                    "Hozircha to'lov uchun karta ma'lumotlari kiritilmagan. Iltimos, admin bilan bog'laning.",
                    keyboardFactory.userMainMenu()
            );
            return;
        }

        session = conversationService.setState(session, ConversationState.USER_PAYMENT_SELECT_ACCOUNT);
        StringBuilder builder = new StringBuilder();
        builder.append("To'lov uchun qarz tanlandi: #").append(debtId).append("\n")
                .append("Qolgan summa: ").append(MoneyFormatter.format(debtService.getRemainingAmount(debt))).append("\n\n")
                .append("Qaysi kartaga to'lov qilasiz?\n\n");

        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (BankAccountDto account : accounts) {
            builder.append("🏦 ").append(account.bankName()).append("\n")
                    .append("Karta egasi: ").append(account.holderName()).append("\n")
                    .append("Karta raqami: ").append(formatCardNumber(account.cardNumber())).append("\n");
            if (account.note() != null && !account.note().isBlank()) {
                builder.append("Izoh: ").append(account.note()).append("\n");
            }
            builder.append("\n");

            rows.add(keyboardFactory.row(keyboardFactory.button(
                    "🏦 " + account.bankName() + " | " + cardTail(account.cardNumber()),
                    "user:payment:account:" + account.id()
            )));
        }

        rows.add(keyboardFactory.row(
                keyboardFactory.button("⬅️ Orqaga", "nav:back"),
                keyboardFactory.button("🏠 Menyu", "menu:main")
        ));
        telegramBotApiClient.sendText(chatId, builder.toString().trim(), keyboardFactory.withRows(rows));
    }

    private void showUserPaymentSelection(ConversationSession session, Long chatId, Long telegramUserId) {
        if (chatId != null) {
            AppUser user = userService.getByTelegramUserId(telegramUserId);
            List<Debt> debts = debtService.getUserDebts(user.getId()).stream()
                    .filter(debt -> debt.getStatus() != DebtStatus.PAID)
                    .toList();
            if (debts.isEmpty()) {
                telegramBotApiClient.sendText(chatId, "Sizda faol qarz mavjud emas.", keyboardFactory.userMainMenu());
                return;
            }
            conversationService.setState(session, ConversationState.USER_PAYMENT_SELECT_DEBT);
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            for (Debt debt : debts) {
                String label = "Qarz #" + debt.getId() + " | " + shortMoney(debtService.getRemainingAmount(debt));
                if (paymentService.hasPendingPayment(user.getId(), debt.getId())) {
                    label += " | Chek kutilmoqda";
                }
                rows.add(keyboardFactory.row(keyboardFactory.button(
                        label,
                        "user:payment:select:" + debt.getId()
                )));
            }
            rows.add(keyboardFactory.row(keyboardFactory.button("Menyu", "menu:main")));
            telegramBotApiClient.sendText(chatId, "Qaysi qarzni to'lamoqchisiz?", keyboardFactory.withRows(rows));
            return;
        }
        AppUser user = userService.getByTelegramUserId(telegramUserId);
        List<Debt> debts = debtService.getUserDebts(user.getId()).stream()
                .filter(debt -> debt.getStatus() != DebtStatus.PAID)
                .toList();
        if (debts.isEmpty()) {
            telegramBotApiClient.sendText(chatId, "Sizda faol qarz mavjud emas.", keyboardFactory.userMainMenu());
            return;
        }
        conversationService.setState(session, ConversationState.USER_PAYMENT_SELECT_DEBT);
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        for (Debt debt : debts) {
            String label = "Qarz #" + debt.getId() + " | " + shortMoney(debtService.getRemainingAmount(debt));
            if (paymentService.hasPendingPayment(user.getId(), debt.getId())) {
                label += " | Chek kutilmoqda";
            }
            rows.add(keyboardFactory.row(keyboardFactory.button(
                    label,
                    "user:payment:select:" + debt.getId()
            )));
        }
        rows.add(keyboardFactory.row(keyboardFactory.button("РЎР‚РЎСџР РЏР’В  Menu", "menu:main")));
        telegramBotApiClient.sendText(chatId, "Qaysi qarzni to'lamoqchisiz?", keyboardFactory.withRows(rows));
    }

    private void sendUserPaymentAmountPrompt(Long chatId, ConversationSession session) {
        Long debtId = payloadLong(session, "selectedDebtId");
        if (debtId == null) {
            showUserPaymentSelection(session, chatId, session.getTelegramUserId());
            return;
        }

        Debt debt = debtService.findDebt(debtId);
        AppUser user = userService.getByTelegramUserId(session.getTelegramUserId());
        if (!debt.getUser().getId().equals(user.getId())) {
            throw new BusinessException("Tanlangan qarz sizga tegishli emas.");
        }
        if (debt.getStatus() == DebtStatus.PAID) {
            throw new BusinessException("Bu qarz allaqachon yopilgan.");
        }
        if (paymentService.hasPendingPayment(user.getId(), debtId)) {
            conversationService.reset(session);
            showPendingPaymentWaitMessage(chatId, user, debtId);
            return;
        }
        BankAccountDto account = selectedBankAccount(session);
        telegramBotApiClient.sendText(
                chatId,
                """
                To'lov uchun ma'lumotlar tayyor.

                Qarz raqami: #%d
                Qolgan summa: %s
                Tanlangan karta: %s
                Karta egasi: %s
                Karta raqami: %s

                Endi to'lov summasini kiriting.
                """.formatted(
                        debtId,
                        MoneyFormatter.format(debtService.getRemainingAmount(debt)),
                        account.bankName(),
                        account.holderName(),
                        formatCardNumber(account.cardNumber())
                ),
                keyboardFactory.backCancel()
        );
    }

    private void showPendingPaymentWaitMessage(Long chatId, AppUser user, Long debtId) {
        PendingPaymentDto pendingPayment = paymentService.findPendingPayment(user.getId(), debtId)
                .orElseThrow(() -> new BusinessException("Bu qarz bo'yicha kutilayotgan to'lov topilmadi."));
        telegramBotApiClient.sendText(
                chatId,
                """
                Bu qarz bo'yicha siz allaqachon chek yuborgansiz.

                Admin tasdig'ini kuting.
                Qarz raqami: #%d
                Kutilayotgan summa: %s
                Yuborilgan vaqt: %s

                Xohlasangiz, adminlarga eslatma yuborishingiz mumkin.
                """.formatted(
                        debtId,
                        MoneyFormatter.format(pendingPayment.requestedAmount()),
                        pendingPayment.createdAt().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
                ),
                pendingPaymentWaitKeyboard(debtId)
        );
    }

    private InlineKeyboardMarkup pendingPaymentWaitKeyboard(Long debtId) {
        return keyboardFactory.withRows(List.of(
                keyboardFactory.row(
                        keyboardFactory.button("🔔 Adminni xabardor qilish", "user:payment:notify:" + debtId),
                        keyboardFactory.button("💳 Boshqa qarzni tanlash", "user:payment")
                ),
                keyboardFactory.row(
                        keyboardFactory.button("🧾 To'lov tarixi", "user:history"),
                        keyboardFactory.button("🏠 Menyu", "menu:main")
                )
        ));
    }

    private void showPaymentHistory(Long chatId, Long telegramUserId) {
        List<PaymentHistoryDto> payments = userService.getPaymentHistory(telegramUserId);
        if (payments.isEmpty()) {
            telegramBotApiClient.sendText(chatId, "To'lov tarixingiz hozircha bo'sh.", keyboardFactory.userMainMenu());
            return;
        }
        StringBuilder builder = new StringBuilder("Oxirgi to'lovlar:\n\n");
        payments.stream().limit(10).forEach(payment -> builder.append("To'lov #").append(payment.paymentId())
                .append(" | ").append(MoneyFormatter.format(payment.amount()))
                .append(" | ").append(paymentStatusLabel(payment.status()))
                .append(" | ").append(payment.createdAt().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")))
                .append("\n"));
        telegramBotApiClient.sendText(chatId, builder.toString(), keyboardFactory.userMainMenu());
        payments.stream()
                .filter(payment -> payment.receiptFileId() != null && !payment.receiptFileId().isBlank())
                .limit(3)
                .forEach(payment -> {
                    try {
                        telegramBotApiClient.sendPhoto(
                                chatId,
                                payment.receiptFileId(),
                                "To'lov #" + payment.paymentId() + " | " + paymentStatusLabel(payment.status()),
                                null
                        );
                    } catch (Throwable throwable) {
                        LOGGER.warn("To'lov tarixidagi chek rasmi yuborilmadi paymentId={}", payment.paymentId(), throwable);
                    }
                });
    }

    private DebtorCreateRequest buildDebtorRequest(Map<String, String> payload) {
        return new DebtorCreateRequest(
                payload.get("firstName"),
                payload.get("lastName"),
                emptyToNull(payload.get("middleName")),
                Integer.valueOf(payload.get("age")),
                payload.get("phoneNumber"),
                payload.get("address"),
                InputParser.parseDate(payload.get("debtDate")),
                payload.get("reasonText"),
                emptyToNull(payload.get("reasonPhotoFileId")),
                new BigDecimal(payload.get("totalAmount")),
                InputParser.parseDate(payload.get("dueDate")),
                emptyToNull(payload.get("note"))
        );
    }

    private QuickDebtorCreateRequest buildQuickDebtorRequest(Map<String, String> payload) {
        return new QuickDebtorCreateRequest(
                payload.get("firstName"),
                payload.get("phoneNumber"),
                new BigDecimal(payload.get("totalAmount"))
        );
    }

    private void sendAddStepPrompt(Long chatId, ConversationSession session) {
        telegramBotApiClient.sendText(chatId, addStepPrompt(session), addStepKeyboard(session.getState()));
    }

    private String addStepPrompt(ConversationSession session) {
        return switch (session.getState()) {
            case ADMIN_QUICK_ADD_NAME -> "Tez qo'shish 1/3\n\nQarzdorning ismini kiriting.";
            case ADMIN_QUICK_ADD_PHONE -> "Tez qo'shish 2/3\n\nTelefon raqamini kiriting.\nNamuna: +998945017234";
            case ADMIN_QUICK_ADD_TOTAL_AMOUNT -> "Tez qo'shish 3/3\n\nQarzdor summani kiriting.\nNamuna: 150000";
            case ADMIN_ADD_FIRST_NAME -> fullStepText(session, "1/11", session.getPayload().get("firstName"), "Qarzdorning ismini kiriting.");
            case ADMIN_ADD_LAST_NAME -> fullStepText(session, "2/11", session.getPayload().get("lastName"), "Familiyasini kiriting.");
            case ADMIN_ADD_MIDDLE_NAME -> fullStepText(session, "3/11", session.getPayload().get("middleName"), "Otasining ismini kiriting. Bo'lmasa - yozing.");
            case ADMIN_ADD_AGE -> fullStepText(session, "4/11", session.getPayload().get("age"), "Yoshini kiriting.");
            case ADMIN_ADD_PHONE -> fullStepText(session, "5/11", session.getPayload().get("phoneNumber"), "Telefon raqamini kiriting.");
            case ADMIN_ADD_ADDRESS -> fullStepText(session, "6/11", session.getPayload().get("address"), "Manzilni kiriting.");
            case ADMIN_ADD_DATE -> fullStepText(session, "7/11", session.getPayload().get("debtDate"), "Qarz sanasini kiriting. Namuna: 2026-04-25");
            case ADMIN_ADD_REASON -> fullStepText(session, "8/11", session.getPayload().get("reasonText"), "Qarz sababi yoki dorilar ro'yxatini yozing.");
            case ADMIN_ADD_REASON_PHOTO -> fullStepText(session, "9/11", session.getPayload().get("reasonPhotoFileId"), "Dorilar rasmi yoki hujjat rasmini yuboring. Kerak bo'lmasa O'tkazib yuborish tugmasini bosing.");
            case ADMIN_ADD_TOTAL_AMOUNT -> fullStepText(session, "10/11", session.getPayload().get("totalAmount"), "Umumiy qarz summasini kiriting.");
            case ADMIN_ADD_DUE_DATE -> fullStepText(session, "11/11", session.getPayload().get("dueDate"), "Qaytarish muddatini kiriting.");
            case ADMIN_ADD_NOTE -> fullStepText(session, "Ixtiyoriy", session.getPayload().get("note"), "Qo'shimcha izoh kiriting. Bo'lmasa - yozing.");
            default -> "Ma'lumot kiriting.";
        };
    }

    private String fullStepText(ConversationSession session, String progress, String currentValue, String instruction) {
        String title = isEditAdd(session) ? "To'liq tahrirlash " : "To'liq qo'shish ";
        String current = currentValue == null || currentValue.isBlank()
                ? ""
                : "\n\nJoriy qiymat: " + currentValue;
        return title + progress + "\n\n" + instruction + current;
    }

    private InlineKeyboardMarkup addStepKeyboard(ConversationState state) {
        return state == ConversationState.ADMIN_ADD_REASON_PHOTO ? reasonPhotoKeyboard() : keyboardFactory.backCancel();
    }

    private InlineKeyboardMarkup addModeKeyboard() {
        return keyboardFactory.withRows(List.of(
                keyboardFactory.row(
                        keyboardFactory.button("Tez qo'shish", "admin:add:quick"),
                        keyboardFactory.button("To'liq qo'shish", "admin:add:full")
                ),
                keyboardFactory.row(keyboardFactory.button("Bekor qilish", "nav:cancel"))
        ));
    }

    private InlineKeyboardMarkup quickCreatedKeyboard(Long debtId) {
        return keyboardFactory.withRows(List.of(
                keyboardFactory.row(keyboardFactory.button("To'liq to'ldirish", "admin:edit:" + debtId)),
                keyboardFactory.row(keyboardFactory.button("Ro'yxat", "admin:list:0"), keyboardFactory.button("Menyu", "menu:main"))
        ));
    }

    private InlineKeyboardMarkup debtDetailKeyboard(Long debtId) {
        return keyboardFactory.withRows(List.of(
                keyboardFactory.row(
                        keyboardFactory.button("Tahrirlash", "admin:edit:" + debtId),
                        keyboardFactory.button("O'chirish", "admin:detail:delete:" + debtId)
                ),
                keyboardFactory.row(keyboardFactory.button("Ro'yxat", "admin:list:0"), keyboardFactory.button("Menyu", "menu:main"))
        ));
    }

    private void preloadFullEditPayload(ConversationSession session, Long debtId) {
        DebtorDetailDto detail = debtService.getDebtDetail(debtId);
        conversationService.put(session, "editDebtId", debtId.toString());
        conversationService.put(session, "firstName", detail.firstName());
        conversationService.put(session, "lastName", detail.lastName());
        conversationService.put(session, "middleName", valueOrDash(detail.middleName()).equals("-") ? "" : detail.middleName());
        conversationService.put(session, "age", detail.age() == null ? "" : detail.age().toString());
        conversationService.put(session, "phoneNumber", PhoneNumberUtils.normalize(detail.phoneNumber()));
        conversationService.put(session, "address", detail.address());
        conversationService.put(session, "debtDate", detail.debtDate().toString());
        conversationService.put(session, "reasonText", detail.reasonText());
        if (detail.reasonPhotoFileId() != null) {
            conversationService.put(session, "reasonPhotoFileId", detail.reasonPhotoFileId());
        }
        conversationService.put(session, "totalAmount", detail.totalAmount().toPlainString());
        conversationService.put(session, "dueDate", detail.dueDate().toString());
        conversationService.put(session, "note", detail.note() == null ? "" : detail.note());
    }

    private boolean isQuickAdd(ConversationSession session) {
        return "quick".equals(session.getPayload().get("addMode"));
    }

    private boolean isEditAdd(ConversationSession session) {
        return "edit".equals(session.getPayload().get("addMode"));
    }

    private String webListUrl() {
        if (applicationProperties.web() == null
                || applicationProperties.web().baseUrl() == null
                || applicationProperties.web().baseUrl().isBlank()
                || applicationProperties.web().accessKey() == null
                || applicationProperties.web().accessKey().isBlank()) {
            return null;
        }
        String baseUrl = applicationProperties.web().baseUrl().trim();
        try {
            URI uri = URI.create(baseUrl);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return null;
            }
            String normalizedHost = host.toLowerCase();
            if ("localhost".equals(normalizedHost)
                    || "127.0.0.1".equals(normalizedHost)
                    || "0.0.0.0".equals(normalizedHost)
                    || normalizedHost.endsWith(".local")) {
                return null;
            }
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return null;
            }
            return baseUrl + "/web/debts?accessKey=" + applicationProperties.web().accessKey();
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("Noto'g'ri web baseUrl sozlangan: {}", baseUrl);
            return null;
        }
    }

    private InlineKeyboardMarkup exportOptionsKeyboard() {
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(keyboardFactory.row(
                keyboardFactory.button("Excel", "admin:export:excel"),
                keyboardFactory.button("PDF", "admin:export:pdf")
        ));
        String webUrl = webListUrl();
        if (webUrl != null) {
            rows.add(keyboardFactory.row(keyboardFactory.urlButton("Veb ko'rish", webUrl)));
        }
        rows.add(keyboardFactory.row(keyboardFactory.button("Menyu", "menu:main")));
        return keyboardFactory.withRows(rows);
    }

    private InlineKeyboardMarkup reasonPhotoKeyboard() {
        return keyboardFactory.withRows(List.of(
                keyboardFactory.row(keyboardFactory.button("O'tkazib yuborish", "admin:add:skipphoto")),
                keyboardFactory.row(keyboardFactory.button("Orqaga", "nav:back"), keyboardFactory.button("Bekor qilish", "nav:cancel"))
        ));
    }

    private InlineKeyboardMarkup exportKeyboard() {
        return keyboardFactory.withRows(List.of(
                keyboardFactory.row(
                        keyboardFactory.button("Excel", "admin:export:excel"),
                        keyboardFactory.button("PDF", "admin:export:pdf")
                ),
                keyboardFactory.row(keyboardFactory.button("Menyu", "menu:main"))
        ));
    }

    private void sendAdminMenu(Long chatId, Long telegramUserId) {
        telegramBotApiClient.sendText(chatId, "Admin menyusi", adminMainMenu(telegramUserId));
    }

    private void sendUserMenu(Long chatId) {
        telegramBotApiClient.sendText(chatId, "Asosiy menyu", keyboardFactory.userMainMenu());
    }

    private void showMainMenu(Long chatId, ConversationSession session) {
        if (session.getActorType() == SessionActorType.ADMIN) {
            sendAdminMenu(chatId, session.getTelegramUserId());
        } else if (session.getActorType() == SessionActorType.USER) {
            sendUserMenu(chatId);
        } else {
            handleStart(session, chatId, session.getTelegramUserId());
        }
    }

    private InlineKeyboardMarkup mainKeyboard(ConversationSession session) {
        if (session.getActorType() == SessionActorType.ADMIN) {
            return adminMainMenu(session.getTelegramUserId());
        }
        if (session.getActorType() == SessionActorType.USER) {
            return keyboardFactory.userMainMenu();
        }
        return null;
    }

    private InlineKeyboardMarkup adminMainMenu(Long telegramUserId) {
        if (telegramUserId == null || !adminService.isAdmin(telegramUserId)) {
            return keyboardFactory.adminMainMenu();
        }
        Admin admin = adminService.getByTelegramUserId(telegramUserId);
        return keyboardFactory.adminMainMenu(paymentService.getUnreadPendingPaymentsCount(admin));
    }

    private ConversationSession syncActorType(ConversationSession session, Long telegramUserId) {
        if (adminService.isAdmin(telegramUserId)) {
            if (session.getActorType() != SessionActorType.ADMIN) {
                return conversationService.setActorType(session, SessionActorType.ADMIN);
            }
            return session;
        }

        if (userService.isUser(telegramUserId)) {
            if (session.getActorType() != SessionActorType.USER) {
                return conversationService.setActorType(session, SessionActorType.USER);
            }
            return session;
        }

        if (session.getActorType() != SessionActorType.GUEST) {
            return conversationService.setActorType(session, SessionActorType.GUEST);
        }
        return session;
    }

    private void ensureAdmin(ConversationSession session) {
        if (session.getActorType() != SessionActorType.ADMIN) {
            throw new BusinessException("Bu bo'lim faqat adminlar uchun.");
        }
    }

    private void ensureUser(ConversationSession session) {
        if (session.getActorType() != SessionActorType.USER) {
            throw new BusinessException("Bu bo'lim faqat foydalanuvchilar uchun.");
        }
    }

    private String getLargestPhotoFileId(List<TelegramPhotoSize> photos) {
        TelegramPhotoSize best = photos.get(0);
        for (TelegramPhotoSize photo : photos) {
            if ((photo.width() != null ? photo.width() : 0) >= (best.width() != null ? best.width() : 0)) {
                best = photo;
            }
        }
        return best.fileId();
    }

    private Long parseLastNumber(String data) {
        return Long.parseLong(data.substring(data.lastIndexOf(':') + 1));
    }

    private int parseLastInt(String data) {
        return Math.toIntExact(parseLastNumber(data));
    }

    private String debtorDetailText(DebtorDetailDto detail) {
        return """
                Qarzdor profili:

                Ism: %s %s %s
                Yosh: %s
                Telefon: %s
                Manzil: %s
                Sana: %s
                Sabab: %s
                Umumiy qarz: %s
                To'langan: %s
                Qolgan: %s
                Muddat: %s
                Status: %s
                Izoh: %s
                """.formatted(
                detail.firstName(),
                detail.lastName(),
                valueOrDash(detail.middleName()),
                valueOrDash(detail.age() == null ? null : detail.age().toString()),
                detail.phoneNumber(),
                detail.address(),
                detail.debtDate().format(DATE_FORMATTER),
                detail.reasonText(),
                MoneyFormatter.format(detail.totalAmount()),
                MoneyFormatter.format(detail.paidAmount()),
                MoneyFormatter.format(detail.remainingAmount()),
                detail.dueDate().format(DATE_FORMATTER),
                debtStatusLabel(detail.status()),
                valueOrDash(detail.note())
        );
    }

    private String shortMoney(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString() + " so'm";
    }

    private String formatDate(String raw) {
        return raw == null ? "-" : InputParser.parseDate(raw).format(DATE_FORMATTER);
    }

    private String valueOrDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private String debtStatusLabel(DebtStatus status) {
        return switch (status) {
            case PAID -> "To'langan";
            case PARTIAL -> "Qisman";
            case UNPAID -> "To'lanmagan";
            case OVERDUE -> "Muddati o'tgan";
        };
    }

    private String paymentStatusLabel(PaymentStatus status) {
        return switch (status) {
            case PENDING -> "Kutilmoqda";
            case APPROVED_FULL -> "To'liq tasdiqlandi";
            case APPROVED_PARTIAL -> "Qisman tasdiqlandi";
            case REJECTED -> "Rad etildi";
        };
    }

    private BankAccountDto selectedBankAccount(ConversationSession session) {
        Long accountId = payloadLong(session, "selectedBankAccountId");
        if (accountId == null) {
            throw new BusinessException("Avval to'lov kartasini tanlang.");
        }
        return bankAccountService.getActiveAccount(accountId);
    }

    private Long payloadLong(ConversationSession session, String key) {
        String value = session.getPayload().get(key);
        if (value == null || value.isBlank()) {
            return null;
        }
        return Long.parseLong(value);
    }

    private String buildPaymentReceiptCaption(BankAccountDto account, String userCaption) {
        StringBuilder builder = new StringBuilder();
        builder.append("Tanlangan karta: ")
                .append(account.bankName())
                .append(" | ")
                .append(account.holderName())
                .append("\nKarta raqami: ")
                .append(formatCardNumber(account.cardNumber()));
        if (account.note() != null && !account.note().isBlank()) {
            builder.append("\nKarta izohi: ").append(account.note());
        }
        if (userCaption != null && !userCaption.isBlank()) {
            builder.append("\nMijoz izohi: ").append(userCaption.trim());
        }
        return builder.toString();
    }

    private String paymentInfoBlock(String receiptCaption) {
        return receiptCaption == null || receiptCaption.isBlank()
                ? ""
                : "\nTo'lov ma'lumoti:\n" + receiptCaption;
    }

    private String formatCardNumber(String cardNumber) {
        if (cardNumber == null) {
            return "-";
        }
        String digits = cardNumber.replaceAll("\\D", "");
        if (digits.isBlank()) {
            return "-";
        }
        return digits.replaceAll("(.{4})(?!$)", "$1 ");
    }

    private String cardTail(String cardNumber) {
        String digits = cardNumber == null ? "" : cardNumber.replaceAll("\\D", "");
        if (digits.length() <= 4) {
            return digits;
        }
        return digits.substring(digits.length() - 4);
    }

    private void sendError(TelegramUpdate update, String message) {
        Long chatId = null;
        if (update.callbackQuery() != null && update.callbackQuery().message() != null && update.callbackQuery().message().chat() != null) {
            chatId = update.callbackQuery().message().chat().id();
        } else if (update.message() != null && update.message().chat() != null) {
            chatId = update.message().chat().id();
        }
        if (chatId != null) {
            telegramBotApiClient.sendText(chatId, message, null);
        }
    }
}

