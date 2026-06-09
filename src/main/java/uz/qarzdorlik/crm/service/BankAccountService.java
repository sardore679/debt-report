package uz.qarzdorlik.crm.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.domain.entity.BankAccount;
import uz.qarzdorlik.crm.domain.enums.AuditActorType;
import uz.qarzdorlik.crm.dto.BankAccountCreateRequest;
import uz.qarzdorlik.crm.dto.BankAccountDto;
import uz.qarzdorlik.crm.exception.NotFoundException;
import uz.qarzdorlik.crm.exception.ValidationException;
import uz.qarzdorlik.crm.repository.BankAccountRepository;

@Service
@Transactional
public class BankAccountService {

    private final BankAccountRepository bankAccountRepository;
    private final AuditLogService auditLogService;

    public BankAccountService(BankAccountRepository bankAccountRepository, AuditLogService auditLogService) {
        this.bankAccountRepository = bankAccountRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<BankAccountDto> getActiveAccounts() {
        return bankAccountRepository.findAllByActiveTrueOrderByCreatedAtDesc()
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public BankAccountDto getActiveAccount(Long accountId) {
        BankAccount bankAccount = bankAccountRepository.findById(accountId)
                .filter(BankAccount::isActive)
                .orElseThrow(() -> new NotFoundException("Tanlangan karta topilmadi"));
        return toDto(bankAccount);
    }

    public BankAccountDto create(BankAccountCreateRequest request, Admin admin) {
        BankAccount bankAccount = new BankAccount();
        bankAccount.setBankName(request.bankName());
        bankAccount.setHolderName(request.holderName());
        bankAccount.setCardNumber(normalizeCardNumber(request.cardNumber()));
        bankAccount.setNote(request.note());
        bankAccount.setCreatedByAdmin(admin);
        bankAccount.setActive(true);
        BankAccount saved = bankAccountRepository.save(bankAccount);
        auditLogService.log(AuditActorType.ADMIN, admin.getPhoneNumber(), "BANK_ACCOUNT_CREATED", "bank_accounts", saved.getId(),
                saved.getBankName() + " " + saved.getCardNumber());
        return toDto(saved);
    }

    private BankAccountDto toDto(BankAccount bankAccount) {
        return new BankAccountDto(
                bankAccount.getId(),
                bankAccount.getBankName(),
                bankAccount.getHolderName(),
                bankAccount.getCardNumber(),
                bankAccount.getNote()
        );
    }

    private String normalizeCardNumber(String cardNumber) {
        if (cardNumber == null || cardNumber.isBlank()) {
            throw new ValidationException("Karta raqami bo'sh bo'lmasligi kerak");
        }
        String digits = cardNumber.replaceAll("\\D", "");
        if (digits.length() < 12 || digits.length() > 19) {
            throw new ValidationException("Karta raqami noto'g'ri");
        }
        return digits;
    }
}
