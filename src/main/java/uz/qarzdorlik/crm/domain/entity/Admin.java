package uz.qarzdorlik.crm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "admins",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_admins_phone", columnNames = "phone_number")
        },
        indexes = {
                @Index(name = "idx_admins_telegram", columnList = "telegram_user_id")
        })
public class Admin extends BaseEntity {

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "phone_number", nullable = false, length = 20)
    private String phoneNumber;

    @Column(name = "telegram_user_id")
    private Long telegramUserId;

    @Column(name = "telegram_chat_id")
    private Long telegramChatId;

    @Column(name = "last_pending_payments_viewed_at")
    private OffsetDateTime lastPendingPaymentsViewedAt;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
