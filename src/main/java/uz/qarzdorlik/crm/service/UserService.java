package uz.qarzdorlik.crm.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.domain.entity.AppUser;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;
import uz.qarzdorlik.crm.dto.BankAccountDto;
import uz.qarzdorlik.crm.dto.DebtBriefDto;
import uz.qarzdorlik.crm.dto.PaymentHistoryDto;
import uz.qarzdorlik.crm.dto.UserDashboardDto;
import uz.qarzdorlik.crm.exception.NotFoundException;
import uz.qarzdorlik.crm.repository.AppUserRepository;
import uz.qarzdorlik.crm.repository.PaymentRepository;

@Service
@Transactional
public class UserService {

    private final AppUserRepository appUserRepository;
    private final DebtService debtService;
    private final PaymentRepository paymentRepository;
    private final BankAccountService bankAccountService;

    public UserService(AppUserRepository appUserRepository,
                       DebtService debtService,
                       PaymentRepository paymentRepository,
                       BankAccountService bankAccountService) {
        this.appUserRepository = appUserRepository;
        this.debtService = debtService;
        this.paymentRepository = paymentRepository;
        this.bankAccountService = bankAccountService;
    }

    public AppUser bindUser(String phoneNumber, Long telegramUserId, Long chatId) {
        String normalized = PhoneNumberUtils.normalize(phoneNumber);
        AppUser user = appUserRepository.findByPhoneNumber(normalized)
                .filter(AppUser::isActive)
                .orElseThrow(() -> new NotFoundException("Bu telefon bo'yicha qarzdor topilmadi"));
        user.setTelegramUserId(telegramUserId);
        user.setTelegramChatId(chatId);
        return appUserRepository.save(user);
    }

    @Transactional(readOnly = true)
    public boolean isUser(Long telegramUserId) {
        return appUserRepository.findByTelegramUserId(telegramUserId)
                .filter(AppUser::isActive)
                .isPresent();
    }

    @Transactional(readOnly = true)
    public boolean canBindUserPhone(String phoneNumber) {
        return appUserRepository.findByPhoneNumber(PhoneNumberUtils.normalize(phoneNumber))
                .filter(AppUser::isActive)
                .isPresent();
    }

    @Transactional(readOnly = true)
    public AppUser getByTelegramUserId(Long telegramUserId) {
        return appUserRepository.findByTelegramUserId(telegramUserId)
                .filter(AppUser::isActive)
                .orElseThrow(() -> new NotFoundException("Sizning profil topilmadi"));
    }

    @Transactional(readOnly = true)
    public UserDashboardDto getDashboardByPhone(String phoneNumber) {
        AppUser user = appUserRepository.findByPhoneNumber(PhoneNumberUtils.normalize(phoneNumber))
                .orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
        return buildDashboard(user);
    }

    @Transactional(readOnly = true)
    public UserDashboardDto getDashboardByTelegram(Long telegramUserId) {
        return buildDashboard(getByTelegramUserId(telegramUserId));
    }

    @Transactional(readOnly = true)
    public List<PaymentHistoryDto> getPaymentHistory(Long telegramUserId) {
        AppUser user = getByTelegramUserId(telegramUserId);
        return getPaymentHistoryByUser(user);
    }

    @Transactional(readOnly = true)
    public List<PaymentHistoryDto> getPaymentHistoryByPhone(String phoneNumber) {
        AppUser user = appUserRepository.findByPhoneNumber(PhoneNumberUtils.normalize(phoneNumber))
                .orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
        return getPaymentHistoryByUser(user);
    }

    private List<PaymentHistoryDto> getPaymentHistoryByUser(AppUser user) {
        return paymentRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(payment -> new PaymentHistoryDto(
                        payment.getId(),
                        payment.getDebt().getId(),
                        payment.getAmount(),
                        payment.getStatus(),
                        payment.getReceiptFileId(),
                        payment.getReceiptCaption(),
                        payment.getCreatedAt(),
                        payment.getProcessedAt(),
                        payment.getAdminComment()
                ))
                .toList();
    }

    private UserDashboardDto buildDashboard(AppUser user) {
        List<Debt> debts = debtService.getUserDebts(user.getId());
        List<Debt> activeDebts = debts.stream()
                .filter(debt -> debt.getStatus() != DebtStatus.PAID)
                .toList();

        BigDecimal totalDebt = activeDebts.stream()
                .map(Debt::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalPaid = activeDebts.stream()
                .map(Debt::getPaidAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = activeDebts.stream()
                .map(debtService::getRemainingAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        DebtStatus overallStatus = activeDebts.isEmpty()
                ? DebtStatus.PAID
                : debtService.calculateOverallUserStatus(user.getId());
        LocalDate nearestDue = activeDebts.stream()
                .filter(debt -> debt.getStatus() != DebtStatus.PAID)
                .map(Debt::getDueDate)
                .sorted()
                .findFirst()
                .orElse(LocalDate.now());
        long daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), nearestDue);
        String motivation = buildMotivation(daysLeft, overallStatus);
        List<DebtBriefDto> debtDtos = activeDebts.stream()
                .map(debt -> new DebtBriefDto(
                        debt.getId(),
                        debt.getCreatedDate(),
                        debt.getTotalAmount(),
                        debt.getPaidAmount(),
                        debtService.getRemainingAmount(debt),
                        debt.getDueDate(),
                        debt.getStatus()
                ))
                .toList();
        List<BankAccountDto> bankAccounts = bankAccountService.getActiveAccounts();
        return new UserDashboardDto(
                user.getFullName(),
                PhoneNumberUtils.format(user.getPhoneNumber()),
                totalDebt,
                totalPaid,
                remaining,
                overallStatus,
                daysLeft,
                motivation,
                debtDtos,
                bankAccounts
        );
    }

    private String buildMotivation(long daysLeft, DebtStatus status) {
        if (status == DebtStatus.PAID) {
            return "Ajoyib, barcha to'lovlaringiz yopilgan. Sizga rahmat.";
        }
        if (daysLeft < 0) {
            return "To'lov muddati o'tgan. Imkon qadar tezroq yopib, history'ni toza saqlang.";
        }
        if (daysLeft == 0) {
            return "Bugun to'lov kuni. Bugunoq yakunlasangiz, hisobingiz ideal holatda qoladi.";
        }
        return "Yaxshi tempdasiz. To'lovni vaqtida qilsangiz, ishonchli mijoz sifatida davom etasiz.";
    }
}
