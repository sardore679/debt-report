package uz.qarzdorlik.crm.service;

import uz.qarzdorlik.crm.exception.ValidationException;

public final class PhoneNumberUtils {

    private PhoneNumberUtils() {
    }

    public static String normalize(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new ValidationException("Telefon raqami bo'sh bo'lmasligi kerak");
        }
        String digits = phoneNumber.replaceAll("\\D", "");
        if (digits.isBlank()) {
            throw new ValidationException("Telefon raqami noto'g'ri");
        }
        if (digits.length() == 9) {
            return "998" + digits;
        }
        if (digits.length() == 10 && digits.startsWith("0")) {
            return "998" + digits.substring(1);
        }
        if (digits.length() == 12 && digits.startsWith("998")) {
            return digits;
        }
        throw new ValidationException("Telefon raqami noto'g'ri. Namuna: +998945017234 yoki 945017234");
    }

    public static String format(String phoneNumber) {
        String normalized = normalize(phoneNumber);
        return "+" + normalized;
    }
}
