package uz.qarzdorlik.crm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import uz.qarzdorlik.crm.domain.enums.ConversationState;
import uz.qarzdorlik.crm.domain.enums.SessionActorType;

@Getter
@Setter
@Entity
@Table(name = "conversation_sessions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_conversation_sessions_telegram_user", columnNames = "telegram_user_id")
        },
        indexes = {
                @Index(name = "idx_conversation_sessions_chat_id", columnList = "chat_id")
        })
public class ConversationSession extends BaseEntity {

    @Column(name = "telegram_user_id", nullable = false)
    private Long telegramUserId;

    @Column(name = "chat_id", nullable = false)
    private Long chatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 20)
    private SessionActorType actorType = SessionActorType.GUEST;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 50)
    private ConversationState state = ConversationState.IDLE;

    @Convert(converter = StringMapJsonConverter.class)
    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private Map<String, String> payload = new HashMap<>();

    @Column(name = "current_page", nullable = false)
    private Integer currentPage = 0;
}
