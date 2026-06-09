package uz.qarzdorlik.crm.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import uz.qarzdorlik.crm.domain.entity.BankAccount;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

    List<BankAccount> findAllByActiveTrueOrderByCreatedAtDesc();
}
