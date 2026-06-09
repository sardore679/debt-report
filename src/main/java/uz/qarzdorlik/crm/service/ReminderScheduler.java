package uz.qarzdorlik.crm.service;

import java.time.LocalDate;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.config.ApplicationProperties;
import uz.qarzdorlik.crm.domain.entity.Debt;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;
import uz.qarzdorlik.crm.repository.DebtRepository;

@Component
public class ReminderScheduler {

    private final DebtRepository debtRepository;
    private final NotificationService notificationService;
    private final AdminService adminService;
    private final ApplicationProperties applicationProperties;

    public ReminderScheduler(DebtRepository debtRepository,
                             NotificationService notificationService,
                             AdminService adminService,
                             ApplicationProperties applicationProperties) {
        this.debtRepository = debtRepository;
        this.notificationService = notificationService;
        this.adminService = adminService;
        this.applicationProperties = applicationProperties;
    }

    @Transactional
    @Scheduled(cron = "0 0 9 * * *")
    public void sendDeadlineReminders() {
        LocalDate today = LocalDate.now();
        LocalDate deadline = today.plusDays(applicationProperties.reminderDaysBefore());
        List<Debt> debts = debtRepository.findAllByStatusInAndDueDateBetween(
                List.of(DebtStatus.UNPAID, DebtStatus.PARTIAL, DebtStatus.OVERDUE),
                today,
                deadline
        );

        for (Debt debt : debts) {
            if (today.equals(debt.getLastReminderAt())) {
                continue;
            }
            debt.setLastReminderAt(today);
            debtRepository.save(debt);
            notificationService.notifyUser(
                    debt.getUser(),
                    "Eslatma: " + debt.getDueDate() + " sanada " + MoneyFormatter.format(debt.getTotalAmount().subtract(debt.getPaidAmount()))
                            + " qarzingiz muddati yaqinlashmoqda."
            );
        }

        List<Debt> overdueDebts = debtRepository.findAllByStatusInAndDueDateLessThanEqual(
                List.of(DebtStatus.UNPAID, DebtStatus.PARTIAL, DebtStatus.OVERDUE),
                today.minusDays(1)
        );
        if (!overdueDebts.isEmpty()) {
            notificationService.notifyAdmins(
                    adminService.getActiveAdmins(),
                    "Diqqat: kechikkan qarzlar soni " + overdueDebts.size() + " ta. Deadline bo'limidan ko'ring."
            );
        }
    }
}
