package uz.qarzdorlik.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uz.qarzdorlik.crm.domain.entity.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
}
