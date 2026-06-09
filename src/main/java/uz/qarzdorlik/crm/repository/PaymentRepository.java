package uz.qarzdorlik.crm.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import uz.qarzdorlik.crm.domain.entity.Payment;
import uz.qarzdorlik.crm.domain.enums.PaymentStatus;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    List<Payment> findAllByStatusOrderByCreatedAtAsc(PaymentStatus status);

    Page<Payment> findAllByStatusOrderByCreatedAtAsc(PaymentStatus status, Pageable pageable);

    Optional<Payment> findFirstByUserIdAndDebtIdAndStatusOrderByCreatedAtDesc(Long userId, Long debtId, PaymentStatus status);

    boolean existsByUserIdAndDebtIdAndStatus(Long userId, Long debtId, PaymentStatus status);

    long countByStatus(PaymentStatus status);

    long countByStatusAndCreatedAtAfter(PaymentStatus status, OffsetDateTime createdAt);
}
