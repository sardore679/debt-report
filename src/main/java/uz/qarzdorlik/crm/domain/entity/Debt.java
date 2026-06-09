package uz.qarzdorlik.crm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import uz.qarzdorlik.crm.domain.enums.DebtStatus;

@Getter
@Setter
@Entity
@Table(name = "debts",
        indexes = {
                @Index(name = "idx_debts_user_id", columnList = "user_id"),
                @Index(name = "idx_debts_created_date", columnList = "created_date"),
                @Index(name = "idx_debts_due_date", columnList = "due_date"),
                @Index(name = "idx_debts_status", columnList = "status")
        })
public class Debt extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Column(name = "created_date", nullable = false)
    private LocalDate createdDate;

    @Column(name = "reason_text", nullable = false, columnDefinition = "TEXT")
    private String reasonText;

    @Column(name = "reason_photo_file_id", length = 255)
    private String reasonPhotoFileId;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "paid_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DebtStatus status = DebtStatus.UNPAID;

    @Column(name = "last_reminder_at")
    private LocalDate lastReminderAt;
}
