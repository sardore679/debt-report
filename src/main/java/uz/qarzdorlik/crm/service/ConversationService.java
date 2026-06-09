package uz.qarzdorlik.crm.service;

import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.domain.entity.ConversationSession;
import uz.qarzdorlik.crm.domain.enums.ConversationState;
import uz.qarzdorlik.crm.domain.enums.SessionActorType;
import uz.qarzdorlik.crm.repository.ConversationSessionRepository;

@Service
@Transactional
public class ConversationService {

    private final ConversationSessionRepository conversationSessionRepository;

    public ConversationService(ConversationSessionRepository conversationSessionRepository) {
        this.conversationSessionRepository = conversationSessionRepository;
    }

    public ConversationSession getOrCreate(Long telegramUserId, Long chatId) {
        return conversationSessionRepository.findByTelegramUserId(telegramUserId)
                .map(session -> {
                    session.setChatId(chatId);
                    return session;
                })
                .orElseGet(() -> {
                    ConversationSession session = new ConversationSession();
                    session.setTelegramUserId(telegramUserId);
                    session.setChatId(chatId);
                    session.setState(ConversationState.WAITING_CONTACT);
                    session.setPayload(new HashMap<>());
                    return conversationSessionRepository.save(session);
                });
    }

    public ConversationSession setActorType(ConversationSession session, SessionActorType actorType) {
        session.setActorType(actorType);
        return conversationSessionRepository.save(session);
    }

    public ConversationSession setState(ConversationSession session, ConversationState state) {
        session.setState(state);
        return conversationSessionRepository.save(session);
    }

    public ConversationSession put(ConversationSession session, String key, String value) {
        Map<String, String> payload = new HashMap<>(session.getPayload());
        payload.put(key, value);
        session.setPayload(payload);
        return conversationSessionRepository.save(session);
    }

    public ConversationSession remove(ConversationSession session, String key) {
        Map<String, String> payload = new HashMap<>(session.getPayload());
        payload.remove(key);
        session.setPayload(payload);
        return conversationSessionRepository.save(session);
    }

    public ConversationSession reset(ConversationSession session) {
        session.setState(ConversationState.IDLE);
        session.setPayload(new HashMap<>());
        session.setCurrentPage(0);
        return conversationSessionRepository.save(session);
    }

    public ConversationSession setPage(ConversationSession session, int page) {
        session.setCurrentPage(page);
        return conversationSessionRepository.save(session);
    }
}
