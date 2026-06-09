package uz.qarzdorlik.crm.service;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.qarzdorlik.crm.domain.entity.SystemSetting;
import uz.qarzdorlik.crm.repository.SystemSettingRepository;

@Service
@Transactional
public class SystemSettingService {

    private final SystemSettingRepository systemSettingRepository;

    public SystemSettingService(SystemSettingRepository systemSettingRepository) {
        this.systemSettingRepository = systemSettingRepository;
    }

    @Transactional(readOnly = true)
    public Optional<String> get(String key) {
        return systemSettingRepository.findById(key).map(SystemSetting::getSettingValue);
    }

    @Transactional(readOnly = true)
    public long getLong(String key, long defaultValue) {
        return get(key).map(Long::parseLong).orElse(defaultValue);
    }

    public void put(String key, String value) {
        SystemSetting setting = systemSettingRepository.findById(key).orElseGet(SystemSetting::new);
        setting.setSettingKey(key);
        setting.setSettingValue(value);
        setting.setUpdatedAt(OffsetDateTime.now());
        systemSettingRepository.save(setting);
    }
}
