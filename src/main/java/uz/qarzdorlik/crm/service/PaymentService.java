package uz.qarzdorlik.crm.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.domain.entity.AppUser;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.domain.entity.Payment;
import uz.qarzdorlik.crm.domain.enums.AuditActorType;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;
import uz.qarzdorlik.crm.domain.enums.PaymentStatus;
import uz.qarzdorlik.crm.dto.PaymentApprovalRequest;
import uz.qarzdorlik.crm.dto.PendingPaymentDto;
import uz.qarzdorlik.crm.exception.NotFoundException;
import uz.qarzdorlik.crm.exception.ValidationException;
import uz.qarzdorlik.crm.repository.PaymentRepository;

@Service
@Transactional
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final DebtService debtService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final AdminService adminService;

    public PaymentService(PaymentRepository paymentRepository,
                          DebtService debtService,
                          AuditLogService auditLogService,
                          NotificationService notificationService,
                          AdminService adminService) {
        this.paymentRepository = paymentRepository;
        this.debtService = debtService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.adminService = adminService;
    }

    public Payment createPendingPayment(AppUser user, Long debtId, BigDecimal amount, String receiptFileId, String caption) {
        Debt debt = debtService.findDebt(debtId);
        if (!debt.getUser().getId().equals(user.getId())) {
            throw new ValidationException("Tanlangan qarz sizga tegishli emas");
        }
        if (hasPendingPayment(user.getId(), debtId)) {
            throw new ValidationException("Bu qarz bo'yicha avval yuborgan chekingiz hali admin tasdig'ini kutmoqda.");
        }
        Payment payment = new Payment();
        payment.setUser(user);
        payment.setDebt(debt);
        payment.setAmount(amount);
        payment.setReceiptFileId(receiptFileId);
        payment.setReceiptCaption(caption);
        payment.setStatus(PaymentStatus.PENDING);
        Payment saved = paymentRepository.save(payment);

        auditLogService.log(AuditActorType.USER, user.getPhoneNumber(), "PAYMENT_RECEIPT_UPLOADED", "payments", saved.getId(),
                "debtId=" + debtId + ", amount=" + amount);
        StringBuilder adminMessage = new StringBuilder()
                .append("Yangi chek keldi.\nMijoz: ")
                .append(user.getFullName())
                .append("\nTelefon: ")
                .append(PhoneNumberUtils.format(user.getPhoneNumber()))
                .append("\nSumma: ")
                .append(MoneyFormatter.format(amount))
                .append("\nPayment ID: ")
                .append(saved.getId());
        if (caption != null && !caption.isBlank()) {
            adminMessage.append("\n\n").append(caption);
        }
        List<Admin> admins = adminService.getActiveAdmins();
        for (Admin admin : admins) {
            notificationService.notifyAdmin(admin, adminMessage + "\n\nCheklar bo'limida yangi cheklar: "
                    + getUnreadPendingPaymentsCount(admin) + " ta.");
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public boolean hasPendingPayment(Long userId, Long debtId) {
        return paymentRepository.existsByUserIdAndDebtIdAndStatus(userId, debtId, PaymentStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public Optional<PendingPaymentDto> findPendingPayment(Long userId, Long debtId) {
        return paymentRepository.findFirstByUserIdAndDebtIdAndStatusOrderByCreatedAtDesc(userId, debtId, PaymentStatus.PENDING)
                .map(this::toPendingDto);
    }

    public void notifyAdminsAboutPendingPayment(AppUser user, Long debtId) {
        PendingPaymentDto payment = findPendingPayment(user.getId(), debtId)
                .orElseThrow(() -> new NotFoundException("Bu qarz bo'yicha kutilayotgan to'lov topilmadi"));
        StringBuilder adminMessage = new StringBuilder()
                .append("Mijoz pending to'lov bo'yicha eslatma yubordi.\n")
                .append("Mijoz: ").append(user.getFullName())
                .append("\nTelefon: ").append(PhoneNumberUtils.format(user.getPhoneNumber()))
                .append("\nQarz ID: ").append(payment.debtId())
                .append("\nKutilayotgan summa: ").append(MoneyFormatter.format(payment.requestedAmount()))
                .append("\nChek yuborilgan vaqt: ").append(payment.createdAt())
                .append("\nPayment ID: ").append(payment.paymentId());
        if (payment.receiptCaption() != null && !payment.receiptCaption().isBlank()) {
            adminMessage.append("\n\n").append(payment.receiptCaption());
        }
        notificationService.notifyAdmins(adminService.getActiveAdmins(), adminMessage.toString());
        auditLogService.log(
                AuditActorType.USER,
                user.getPhoneNumber(),
                "PAYMENT_PENDING_REMINDER_SENT",
                "payments",
                payment.paymentId(),
                "debtId=" + debtId
        );
    }

    public Page<PendingPaymentDto> getPendingPayments(int page, int size) {
        archiveClosedDebtPendingPayments();
        return paymentRepository.findAllByStatusOrderByCreatedAtAsc(PaymentStatus.PENDING, PageRequest.of(page, size))
                .map(this::toPendingDto);
    }

    public long getUnreadPendingPaymentsCount(Admin admin) {
        archiveClosedDebtPendingPayments();
        if (admin.getLastPendingPaymentsViewedAt() == null) {
            return paymentRepository.countByStatus(PaymentStatus.PENDING);
        }
        return paymentRepository.countByStatusAndCreatedAtAfter(PaymentStatus.PENDING, admin.getLastPendingPaymentsViewedAt());
    }

    public PendingPaymentDto getPendingPayment(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new NotFoundException("Payment topilmadi"));
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new NotFoundException("Bu chek endi aktiv emas");
        }
        if (archiveIfDebtClosed(payment, null)) {
            throw new NotFoundException("Bu chek arxivlandi, chunki qarz allaqachon yopilgan");
        }
        return toPendingDto(payment);
    }

    public PendingPaymentDto approvePayment(PaymentApprovalRequest request, Admin admin) {
        Payment payment = paymentRepository.findById(request.paymentId())
                .orElseThrow(() -> new NotFoundException("Payment topilmadi"));
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ValidationException("Bu payment allaqachon ko'rib chiqilgan");
        }

        Debt debt = payment.getDebt();
        if (archiveIfDebtClosed(payment, admin)) {
            return toPendingDto(payment);
        }
        BigDecimal remaining = debtService.getRemainingAmount(debt);

        if (request.fullApprove()) {
            debt.setPaidAmount(debt.getTotalAmount());
            payment.setStatus(PaymentStatus.APPROVED_FULL);
        } else {
            if (request.approvedAmount() == null) {
                throw new ValidationException("Qisman tasdiqlash uchun summa kiriting");
            }
            BigDecimal approvedAmount = request.approvedAmount();
            if (approvedAmount.compareTo(BigDecimal.ZERO) <= 0 || approvedAmount.compareTo(remaining) > 0) {
                throw new ValidationException("Tasdiqlanadigan summa noto'g'ri");
            }
            debt.setPaidAmount(debt.getPaidAmount().add(approvedAmount));
            payment.setStatus(PaymentStatus.APPROVED_PARTIAL);
        }

        debtService.refreshStatus(debt);
        payment.setAdminComment(request.adminComment());
        payment.setProcessedAt(OffsetDateTime.now());
        payment.setProcessedByAdmin(admin);
        paymentRepository.save(payment);

        BigDecimal newRemaining = debtService.getRemainingAmount(debt);
        auditLogService.log(AuditActorType.ADMIN, admin.getPhoneNumber(), "PAYMENT_APPROVED", "payments", payment.getId(),
                "remaining=" + newRemaining);
        notificationService.notifyUser(payment.getUser(),
                newRemaining.compareTo(BigDecimal.ZERO) == 0
                        ? "Siz qarzni to'liq yopdingiz. Rahmat."
                        : "To'lovingiz tasdiqlandi. Sizda yana " + MoneyFormatter.format(newRemaining) + " qoldi.");
        return new PendingPaymentDto(
                payment.getId(),
                debt.getId(),
                payment.getUser().getId(),
                payment.getUser().getFullName(),
                PhoneNumberUtils.format(payment.getUser().getPhoneNumber()),
                debt.getTotalAmount(),
                debt.getPaidAmount(),
                payment.getAmount(),
                payment.getReceiptFileId(),
                payment.getReceiptCaption(),
                payment.getStatus(),
                debt.getStatus(),
                payment.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<Payment> getUserPayments(Long userId) {
        return paymentRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
    }

    private void archiveClosedDebtPendingPayments() {
        paymentRepository.findAllByStatusOrderByCreatedAtAsc(PaymentStatus.PENDING)
                .forEach(payment -> archiveIfDebtClosed(payment, null));
    }

    private boolean archiveIfDebtClosed(Payment payment, Admin admin) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return false;
        }

        Debt debt = payment.getDebt();
        debtService.refreshStatus(debt);
        BigDecimal remaining = debtService.getRemainingAmount(debt);
        if (remaining.compareTo(BigDecimal.ZERO) > 0 && debt.getStatus() != DebtStatus.PAID) {
            return false;
        }

        payment.setStatus(PaymentStatus.REJECTED);
        payment.setAdminComment("Qarz allaqachon yopilgani sabab chek arxivlandi.");
        payment.setProcessedAt(OffsetDateTime.now());
        payment.setProcessedByAdmin(admin);
        paymentRepository.save(payment);
        auditLogService.log(
                admin == null ? AuditActorType.SYSTEM : AuditActorType.ADMIN,
                admin == null ? "system" : admin.getPhoneNumber(),
                "PAYMENT_ARCHIVED_STALE",
                "payments",
                payment.getId(),
                "debtId=" + debt.getId()
        );
        return true;
    }

    private PendingPaymentDto toPendingDto(Payment payment) {
        debtService.refreshStatus(payment.getDebt());
        return new PendingPaymentDto(
                payment.getId(),
                payment.getDebt().getId(),
                payment.getUser().getId(),
                payment.getUser().getFullName(),
                PhoneNumberUtils.format(payment.getUser().getPhoneNumber()),
                payment.getDebt().getTotalAmount(),
                payment.getDebt().getPaidAmount(),
                payment.getAmount(),
                payment.getReceiptFileId(),
                payment.getReceiptCaption(),
                payment.getStatus(),
                payment.getDebt().getStatus(),
                payment.getCreatedAt()
        );
    }
}
