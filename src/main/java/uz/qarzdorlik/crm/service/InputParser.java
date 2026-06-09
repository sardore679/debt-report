package uz.qarzdorlik.crm.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import uz.qarzdorlik.crm.exception.ValidationException;

public final class InputParser {

    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd.MM.yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy")
    );

    private InputParser() {
    }

    public static Integer parseInteger(String value, String fieldName) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw new ValidationException(fieldName + " butun son bo'lishi kerak");
        }
    }

    public static BigDecimal parseAmount(String value) {
        try {
            String normalized = value.replace(" ", "").replace(",", ".");
            return new BigDecimal(normalized);
        } catch (NumberFormatException exception) {
            throw new ValidationException("Summa noto'g'ri formatda");
        }
    }

    public static LocalDate parseDate(String value) {
        String trimmed = value.trim();
        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(trimmed, formatter);
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new ValidationException("Sana formati noto'g'ri. Namuna: 2026-04-25 yoki 25.04.2026");
    }
}
