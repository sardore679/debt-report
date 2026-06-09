package uz.qarzdorlik.crm.config;

import jakarta.validation.constraints.Min;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app")
public record ApplicationProperties(
        List<String> bootstrapAdminPhones,
        @Min(1) int reminderDaysBefore,
        StorageProperties storage,
        WebProperties web
) {

    public record StorageProperties(Path uploadDir) {
    }

    public record WebProperties(String baseUrl, String accessKey) {
    }
}
