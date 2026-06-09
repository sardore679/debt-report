package uz.qarzdorlik.crm.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.domain.entity.AppUser;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.domain.enums.AuditActorType;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;
import uz.qarzdorlik.crm.dto.AdminStatsDto;
import uz.qarzdorlik.crm.dto.DebtListItemDto;
import uz.qarzdorlik.crm.dto.DebtUpdateByPhoneRequest;
import uz.qarzdorlik.crm.dto.DebtorCreateRequest;
import uz.qarzdorlik.crm.dto.DebtorDetailDto;
import uz.qarzdorlik.crm.dto.QuickDebtorCreateRequest;
import uz.qarzdorlik.crm.exception.NotFoundException;
import uz.qarzdorlik.crm.exception.ValidationException;
import uz.qarzdorlik.crm.repository.AppUserRepository;
import uz.qarzdorlik.crm.repository.DebtRepository;

@Service
@Transactional
public class DebtService {

    private static final List<DebtStatus> ACTIVE_DEBT_STATUSES = List.of(DebtStatus.UNPAID, DebtStatus.PARTIAL, DebtStatus.OVERDUE);
    private static final String QUICK_ADD_LAST_NAME = "Kiritilmagan";
    private static final String QUICK_ADD_ADDRESS = "Kiritilmagan";
    private static final String QUICK_ADD_REASON = "Tez qo'shish orqali yaratildi";
    private static final String QUICK_ADD_NOTE = "Tez qo'shish orqali yaratildi. To'liq ma'lumot keyin tahrirlanadi.";

    private final AppUserRepository appUserRepository;
    private final DebtRepository debtRepository;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final AdminService adminService;

    public DebtService(AppUserRepository appUserRepository,
                       DebtRepository debtRepository,
                       AuditLogService auditLogService,
                       NotificationService notificationService,
                       AdminService adminService) {
        this.appUserRepository = appUserRepository;
        this.debtRepository = debtRepository;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.adminService = adminService;
    }

    public DebtorDetailDto createDebtor(DebtorCreateRequest request, Admin admin) {
        String phone = PhoneNumberUtils.normalize(request.phoneNumber());
        AppUser user = appUserRepository.findByPhoneNumber(phone).orElseGet(AppUser::new);
        applyUserFields(user, request.firstName(), request.lastName(), request.middleName(), request.age(), phone, request.address());
        AppUser savedUser = appUserRepository.save(user);

        Debt debt = new Debt();
        debt.setUser(savedUser);
        applyDebtFields(debt, request.debtDate(), request.reasonText(), request.reasonPhotoFileId(), request.totalAmount(), request.dueDate(), request.note());
        refreshStatus(debt);
        Debt savedDebt = debtRepository.save(debt);

        auditLogService.log(AuditActorType.ADMIN, admin.getPhoneNumber(), "DEBT_CREATED", "debts", savedDebt.getId(),
                "phone=" + phone + ", total=" + request.totalAmount());
        return toDetailDto(savedDebt);
    }

    public DebtorDetailDto createQuickDebtor(QuickDebtorCreateRequest request, Admin admin) {
        String phone = PhoneNumberUtils.normalize(request.phoneNumber());
        AppUser user = appUserRepository.findByPhoneNumber(phone).orElseGet(AppUser::new);
        applyQuickUserFields(user, request.firstName(), phone);
        AppUser savedUser = appUserRepository.save(user);

        Debt debt = new Debt();
        debt.setUser(savedUser);
        applyDebtFields(
                debt,
                LocalDate.now(),
                QUICK_ADD_REASON,
                null,
                request.totalAmount(),
                LocalDate.now().plusDays(30),
                QUICK_ADD_NOTE
        );
        refreshStatus(debt);
        Debt savedDebt = debtRepository.save(debt);

        auditLogService.log(AuditActorType.ADMIN, admin.getPhoneNumber(), "DEBT_QUICK_CREATED", "debts", savedDebt.getId(),
                "phone=" + phone + ", total=" + request.totalAmount());
        return toDetailDto(savedDebt);
    }

    public DebtorDetailDto updateDebtor(Long debtId, DebtorCreateRequest request, Admin admin) {
        Debt debt = findDebt(debtId);
        AppUser user = debt.getUser();
        String phone = PhoneNumberUtils.normalize(request.phoneNumber());
        validatePhoneAvailability(phone, user.getId());

        applyUserFields(user, request.firstName(), request.lastName(), request.middleName(), request.age(), phone, request.address());
        appUserRepository.save(user);

        applyDebtFields(debt, request.debtDate(), request.reasonText(), request.reasonPhotoFileId(), request.totalAmount(), request.dueDate(), request.note());
        if (debt.getPaidAmount().compareTo(debt.getTotalAmount()) > 0) {
            throw new ValidationException("Yangi qarz summasi to'langan summadan kichik bo'lishi mumkin emas");
        }
        refreshStatus(debt);
        Debt savedDebt = debtRepository.save(debt);

        auditLogService.log(AuditActorType.ADMIN, admin.getPhoneNumber(), "DEBT_UPDATED", "debts", savedDebt.getId(),
                "phone=" + phone + ", total=" + request.totalAmount());
        notificationService.notifyUser(savedDebt.getUser(), "Hurmatli mijoz, qarz ma'lumotlaringiz yangilandi.");
        return toDetailDto(savedDebt);
    }

    @Transactional(readOnly = true)
    public Page<DebtListItemDto> listDebts(int page, int size) {
        return debtRepository.findAllByStatusInOrderByCreatedDateDescIdDesc(ACTIVE_DEBT_STATUSES, PageRequest.of(page, size))
                .map(this::toListDto);
    }

    @Transactional(readOnly = true)
    public Page<DebtListItemDto> filterByMinimumAmount(BigDecimal amount, int page, int size) {
        return debtRepository.findAllByStatusInAndTotalAmountGreaterThanEqualOrderByTotalAmountDescCreatedDateDesc(
                        ACTIVE_DEBT_STATUSES,
                        amount,
                        PageRequest.of(page, size)
                )
                .map(this::toListDto);
    }

    @Transactional(readOnly = true)
    public Page<DebtListItemDto> search(String query, int page, int size) {
        return debtRepository.searchActive(query.trim(), ACTIVE_DEBT_STATUSES, PageRequest.of(page, size))
                .map(this::toListDto);
    }

    @Transactional(readOnly = true)
    public DebtorDetailDto getDebtDetail(Long debtId) {
        return toDetailDto(findDebt(debtId));
    }

    public DebtorDetailDto updateDebtByPhone(DebtUpdateByPhoneRequest request, Admin admin) {
        return updateDebtById(getActiveDebtByPhone(request.phoneNumber()).getId(), request.fullyPaid(), request.amount(), admin);
    }

    public DebtorDetailDto updateDebtById(Long debtId, boolean fullyPaid, BigDecimal amount, Admin admin) {
        Debt debt = findDebt(debtId);
        BigDecimal currentRemaining = getRemainingAmount(debt);
        if (fullyPaid) {
            debt.setPaidAmount(debt.getTotalAmount());
        } else {
            if (amount == null) {
                throw new ValidationException("Qisman to'lov uchun summa kiritilishi kerak");
            }
            BigDecimal updatedPaid = debt.getPaidAmount().add(amount);
            if (updatedPaid.compareTo(debt.getTotalAmount()) > 0) {
                throw new ValidationException("To'lov summasi qarzdan oshib ketdi");
            }
            debt.setPaidAmount(updatedPaid);
        }
        refreshStatus(debt);
        Debt savedDebt = debtRepository.save(debt);
        BigDecimal remaining = getRemainingAmount(savedDebt);

        auditLogService.log(AuditActorType.ADMIN, admin.getPhoneNumber(), "DEBT_UPDATED_BY_PHONE", "debts", savedDebt.getId(),
                "oldRemaining=" + currentRemaining + ", newRemaining=" + remaining);
        notificationService.notifyUser(savedDebt.getUser(),
                remaining.compareTo(BigDecimal.ZERO) == 0
                        ? "Hurmatli mijoz, sizning qarzingiz to'liq yopildi. Rahmat."
                        : "Hurmatli mijoz, qarzingiz yangilandi. Qolgan summa: " + MoneyFormatter.format(remaining));
        return toDetailDto(savedDebt);
    }

    public void deleteByPhone(String phoneNumber, Admin admin) {
        AppUser user = appUserRepository.findByPhoneNumber(PhoneNumberUtils.normalize(phoneNumber))
                .orElseThrow(() -> new NotFoundException("Bu telefon raqam bo'yicha qarzdor topilmadi"));
        auditLogService.log(AuditActorType.ADMIN, admin.getPhoneNumber(), "USER_DELETED", "users", user.getId(), user.getPhoneNumber());
        appUserRepository.delete(user);
    }

    public void deleteByDebtId(Long debtId, Admin admin) {
        Debt debt = findDebt(debtId);
        deleteByPhone(debt.getUser().getPhoneNumber(), admin);
    }

    @Transactional(readOnly = true)
    public Page<DebtListItemDto> upcomingDeadlines(int days, int page, int size) {
        LocalDate now = LocalDate.now();
        List<Debt> debts = new ArrayList<>(debtRepository.findAllByStatusInAndDueDateBetween(
                List.of(DebtStatus.UNPAID, DebtStatus.PARTIAL, DebtStatus.OVERDUE),
                now,
                now.plusDays(days)));
        debts.sort(Comparator.comparing(Debt::getDueDate).thenComparing(Debt::getId));
        return slice(debts, page, size).map(this::toListDto);
    }

    @Transactional(readOnly = true)
    public List<Debt> findAllForExport() {
        return debtRepository.findAllWithUserByStatusInOrderByCreatedDateDesc(ACTIVE_DEBT_STATUSES).stream()
                .peek(this::refreshStatus)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Debt> getUserDebts(Long userId) {
        List<Debt> debts = debtRepository.findAllByUserIdOrderByCreatedDateDesc(userId);
        debts.forEach(this::refreshStatus);
        return debts;
    }

    @Transactional(readOnly = true)
    public AdminStatsDto getAdminStats() {
        LocalDate today = LocalDate.now();
        BigDecimal weekly = debtRepository.sumTotalAmountBetween(today.minusDays(6), today);
        BigDecimal monthly = debtRepository.sumTotalAmountBetween(today.withDayOfMonth(1), today);
        BigDecimal yearly = debtRepository.sumTotalAmountBetween(today.withDayOfYear(1), today);
        BigDecimal totalAmount = debtRepository.sumAllTotalAmount();
        BigDecimal totalPaid = debtRepository.sumAllPaidAmount();
        BigDecimal totalUnpaid = totalAmount.subtract(totalPaid).max(BigDecimal.ZERO);

        long paidUsers = 0;
        long unpaidUsers = 0;
        long partialUsers = 0;
        for (AppUser user : appUserRepository.findAll()) {
            if (!user.isActive()) {
                continue;
            }
            DebtStatus status = calculateOverallUserStatus(user.getId());
            if (status == DebtStatus.PAID) {
                paidUsers++;
            } else if (status == DebtStatus.PARTIAL) {
                partialUsers++;
            } else if (status == DebtStatus.UNPAID || status == DebtStatus.OVERDUE) {
                unpaidUsers++;
            }
        }

        return new AdminStatsDto(weekly, monthly, yearly, totalPaid, totalUnpaid, paidUsers, unpaidUsers, partialUsers);
    }

    @Transactional(readOnly = true)
    public DebtStatus calculateOverallUserStatus(Long userId) {
        List<Debt> debts = getUserDebts(userId);
        if (debts.isEmpty()) {
            return DebtStatus.PAID;
        }
        boolean hasPartial = false;
        boolean hasUnpaid = false;
        boolean hasOverdue = false;
        for (Debt debt : debts) {
            refreshStatus(debt);
            DebtStatus status = debt.getStatus();
            if (status == DebtStatus.PARTIAL) {
                hasPartial = true;
            }
            if (status == DebtStatus.UNPAID) {
                hasUnpaid = true;
            }
            if (status == DebtStatus.OVERDUE) {
                hasOverdue = true;
            }
        }
        if (hasOverdue) {
            return DebtStatus.OVERDUE;
        }
        if (hasPartial) {
            return DebtStatus.PARTIAL;
        }
        if (hasUnpaid) {
            return DebtStatus.UNPAID;
        }
        return DebtStatus.PAID;
    }

    @Transactional(readOnly = true)
    public BigDecimal getRemainingAmount(Debt debt) {
        return debt.getTotalAmount().subtract(debt.getPaidAmount()).max(BigDecimal.ZERO);
    }

    public Debt refreshStatus(Debt debt) {
        BigDecimal remaining = getRemainingAmount(debt);
        if (remaining.compareTo(BigDecimal.ZERO) == 0) {
            debt.setStatus(DebtStatus.PAID);
        } else if (debt.getPaidAmount().compareTo(BigDecimal.ZERO) > 0) {
            debt.setStatus(DebtStatus.PARTIAL);
        } else if (debt.getDueDate().isBefore(LocalDate.now())) {
            debt.setStatus(DebtStatus.OVERDUE);
        } else {
            debt.setStatus(DebtStatus.UNPAID);
        }
        return debt;
    }

    public Debt getActiveDebtByPhone(String phoneNumber) {
        AppUser user = appUserRepository.findByPhoneNumber(PhoneNumberUtils.normalize(phoneNumber))
                .orElseThrow(() -> new NotFoundException("Bu telefon bo'yicha foydalanuvchi topilmadi"));
        return debtRepository.findAllByUserIdOrderByCreatedDateDesc(user.getId()).stream()
                .peek(this::refreshStatus)
                .filter(debt -> debt.getStatus() != DebtStatus.PAID)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Aktiv qarz topilmadi"));
    }

    public Debt findDebt(Long id) {
        Debt debt = debtRepository.findById(id).orElseThrow(() -> new NotFoundException("Qarz topilmadi"));
        refreshStatus(debt);
        return debt;
    }

    private void validatePhoneAvailability(String phoneNumber, Long currentUserId) {
        appUserRepository.findByPhoneNumber(phoneNumber)
                .filter(existing -> currentUserId == null || !existing.getId().equals(currentUserId))
                .ifPresent(existing -> {
                    throw new ValidationException("Bu telefon raqam allaqachon boshqa mijozga biriktirilgan");
                });
    }

    private void applyUserFields(AppUser user,
                                 String firstName,
                                 String lastName,
                                 String middleName,
                                 Integer age,
                                 String phoneNumber,
                                 String address) {
        user.setFirstName(firstName.trim());
        user.setLastName(lastName.trim());
        user.setMiddleName(middleName);
        user.setAge(age);
        user.setPhoneNumber(phoneNumber);
        user.setAddress(address.trim());
        user.setActive(true);
    }

    private void applyQuickUserFields(AppUser user, String firstName, String phoneNumber) {
        boolean isNewUser = user.getId() == null;
        user.setFirstName(firstName.trim());
        user.setPhoneNumber(phoneNumber);
        user.setActive(true);
        if (isNewUser) {
            user.setLastName(QUICK_ADD_LAST_NAME);
            user.setMiddleName(null);
            user.setAge(null);
            user.setAddress(QUICK_ADD_ADDRESS);
            return;
        }
        if (user.getLastName() == null || user.getLastName().isBlank()) {
            user.setLastName(QUICK_ADD_LAST_NAME);
        }
        if (user.getAddress() == null || user.getAddress().isBlank()) {
            user.setAddress(QUICK_ADD_ADDRESS);
        }
    }

    private void applyDebtFields(Debt debt,
                                 LocalDate debtDate,
                                 String reasonText,
                                 String reasonPhotoFileId,
                                 BigDecimal totalAmount,
                                 LocalDate dueDate,
                                 String note) {
        debt.setCreatedDate(debtDate);
        debt.setReasonText(reasonText);
        debt.setReasonPhotoFileId(reasonPhotoFileId);
        debt.setTotalAmount(totalAmount);
        if (debt.getPaidAmount() == null) {
            debt.setPaidAmount(BigDecimal.ZERO);
        }
        debt.setDueDate(dueDate);
        debt.setNote(note);
    }

    private DebtorDetailDto toDetailDto(Debt debt) {
        AppUser user = debt.getUser();
        return new DebtorDetailDto(
                debt.getId(),
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getMiddleName(),
                user.getAge(),
                PhoneNumberUtils.format(user.getPhoneNumber()),
                user.getAddress(),
                debt.getCreatedDate(),
                debt.getReasonText(),
                debt.getReasonPhotoFileId(),
                debt.getTotalAmount(),
                debt.getPaidAmount(),
                getRemainingAmount(debt),
                debt.getDueDate(),
                debt.getNote(),
                debt.getStatus()
        );
    }

    private DebtListItemDto toListDto(Debt debt) {
        AppUser user = debt.getUser();
        return new DebtListItemDto(
                debt.getId(),
                user.getId(),
                user.getFullName(),
                PhoneNumberUtils.format(user.getPhoneNumber()),
                debt.getCreatedDate(),
                debt.getTotalAmount(),
                debt.getPaidAmount(),
                getRemainingAmount(debt),
                debt.getDueDate(),
                debt.getStatus()
        );
    }

    private Page<Debt> slice(List<Debt> debts, int page, int size) {
        int from = page * size;
        if (from >= debts.size()) {
            return new PageImpl<>(List.of(), PageRequest.of(page, size), debts.size());
        }
        int to = Math.min(from + size, debts.size());
        return new PageImpl<>(debts.subList(from, to), PageRequest.of(page, size), debts.size());
    }
}
