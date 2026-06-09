package uz.qarzdorlik.crm.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.telegram")
public record BotProperties(
        @NotBlank String token,
        @NotBlank String botUsername,
        @Min(1) int pollTimeoutSeconds,
        @Min(1) int pageSize
) {
}
