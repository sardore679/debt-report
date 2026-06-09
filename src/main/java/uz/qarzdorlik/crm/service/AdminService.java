package uz.qarzdorlik.crm.service;

import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.config.ApplicationProperties;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.exception.NotFoundException;
import uz.qarzdorlik.crm.exception.UnauthorizedException;
import uz.qarzdorlik.crm.repository.AdminRepository;

@Service
@Transactional
public class AdminService {

    private final AdminRepository adminRepository;
    private final ApplicationProperties applicationProperties;

    public AdminService(AdminRepository adminRepository, ApplicationProperties applicationProperties) {
        this.adminRepository = adminRepository;
        this.applicationProperties = applicationProperties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void bootstrapAdmins() {
        if (applicationProperties.bootstrapAdminPhones() == null) {
            return;
        }

        Set<String> allowedPhones = new LinkedHashSet<>();
        for (String phone : applicationProperties.bootstrapAdminPhones()) {
            if (phone == null || phone.isBlank()) {
                continue;
            }
            allowedPhones.add(PhoneNumberUtils.normalize(phone));
        }

        if (allowedPhones.isEmpty()) {
            return;
        }

        adminRepository.findAll().forEach(existingAdmin -> {
            boolean allowed = allowedPhones.contains(existingAdmin.getPhoneNumber());
            existingAdmin.setActive(allowed);
            if (!allowed) {
                existingAdmin.setTelegramUserId(null);
                existingAdmin.setTelegramChatId(null);
            }
            adminRepository.save(existingAdmin);
        });

        for (String normalized : allowedPhones) {
            adminRepository.findByPhoneNumber(normalized).orElseGet(() -> {
                Admin admin = new Admin();
                admin.setPhoneNumber(normalized);
                admin.setFullName("Bootstrap admin " + normalized);
                admin.setActive(true);
                return adminRepository.save(admin);
            });
        }
    }

    @Transactional(readOnly = true)
    public Admin getByTelegramUserId(Long telegramUserId) {
        return adminRepository.findByTelegramUserId(telegramUserId)
                .filter(Admin::isActive)
                .orElseThrow(() -> new UnauthorizedException("Siz admin sifatida ro'yxatdan o'tmagansiz"));
    }

    @Transactional(readOnly = true)
    public boolean isAdmin(Long telegramUserId) {
        return adminRepository.findByTelegramUserId(telegramUserId).filter(Admin::isActive).isPresent();
    }

    @Transactional(readOnly = true)
    public boolean canBindAdminPhone(String phoneNumber) {
        String normalized = PhoneNumberUtils.normalize(phoneNumber);
        if (adminRepository.findByPhoneNumber(normalized).filter(Admin::isActive).isPresent()) {
            return true;
        }
        return adminRepository.countByActiveTrue() == 0;
    }

    @Transactional(readOnly = true)
    public Optional<Admin> findActiveByPhoneNumber(String phoneNumber) {
        return adminRepository.findByPhoneNumber(PhoneNumberUtils.normalize(phoneNumber)).filter(Admin::isActive);
    }

    public Admin bindAdmin(String phoneNumber, Long telegramUserId, Long chatId, String displayName) {
        String normalized = PhoneNumberUtils.normalize(phoneNumber);
        Admin admin = adminRepository.findByPhoneNumber(normalized)
                .orElseGet(() -> createFirstAdmin(normalized, displayName));
        admin.setTelegramUserId(telegramUserId);
        admin.setTelegramChatId(chatId);
        admin.setActive(true);
        if (displayName != null && !displayName.isBlank()) {
            admin.setFullName(displayName);
        }
        return adminRepository.save(admin);
    }

    @Transactional(readOnly = true)
    public List<Admin> getActiveAdmins() {
        return adminRepository.findAllByActiveTrueOrderByCreatedAtAsc();
    }

    @Transactional(readOnly = true)
    public Admin getByPhoneNumber(String phoneNumber) {
        return adminRepository.findByPhoneNumber(PhoneNumberUtils.normalize(phoneNumber))
                .filter(Admin::isActive)
                .orElseThrow(() -> new NotFoundException("Admin topilmadi"));
    }

    public Admin markPendingPaymentsViewed(Long telegramUserId) {
        Admin admin = getByTelegramUserId(telegramUserId);
        admin.setLastPendingPaymentsViewedAt(OffsetDateTime.now());
        return adminRepository.save(admin);
    }

    private Admin createFirstAdmin(String phoneNumber, String displayName) {
        if (adminRepository.countByActiveTrue() > 0) {
            throw new NotFoundException("Bu telefon raqam adminlar ro'yxatida topilmadi");
        }

        Admin admin = new Admin();
        admin.setPhoneNumber(phoneNumber);
        admin.setFullName(displayName != null && !displayName.isBlank() ? displayName : "Birinchi admin");
        admin.setActive(true);
        return admin;
    }
}
