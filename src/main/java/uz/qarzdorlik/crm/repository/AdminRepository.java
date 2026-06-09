package uz.qarzdorlik.crm.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import uz.qarzdorlik.crm.domain.entity.Admin;

public interface AdminRepository extends JpaRepository<Admin, Long> {

    Optional<Admin> findByPhoneNumber(String phoneNumber);

    Optional<Admin> findByTelegramUserId(Long telegramUserId);

    List<Admin> findAllByActiveTrueOrderByCreatedAtAsc();

    long countByActiveTrue();
}
