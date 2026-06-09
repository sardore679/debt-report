package uz.qarzdorlik.crm.service;

import java.math.BigDecimal;
import java.text.DecimalFormat;

public final class MoneyFormatter {

    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("#,##0.00");

    private MoneyFormatter() {
    }

    public static String format(BigDecimal amount) {
        return DECIMAL_FORMAT.format(amount) + " so'm";
    }
}
