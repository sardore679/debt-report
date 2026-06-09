package uz.qarzdorlik.crm.service;

import org.springframework.stereotype.Service;
import uz.qarzdorlik.crm.domain.entity.AuditLog;
import uz.qarzdorlik.crm.domain.enums.AuditActorType;
import uz.qarzdorlik.crm.repository.AuditLogRepository;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(AuditActorType actorType, String actorPhone, String action, String entityType, Long entityId, String payload) {
        AuditLog auditLog = new AuditLog();
        auditLog.setActorType(actorType);
        auditLog.setActorPhone(actorPhone);
        auditLog.setAction(action);
        auditLog.setEntityType(entityType);
        auditLog.setEntityId(entityId);
        auditLog.setPayload(payload);
        auditLogRepository.save(auditLog);
    }
}
