package uz.qarzdorlik.crm.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import uz.qarzdorlik.crm.domain.entity.ConversationSession;

public interface ConversationSessionRepository extends JpaRepository<ConversationSession, Long> {

    Optional<ConversationSession> findByTelegramUserId(Long telegramUserId);
}
