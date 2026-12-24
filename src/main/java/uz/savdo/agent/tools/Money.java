package uz.savdo.agent.tools;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** So'm summasini ko'rsatish: 0 xona, HALF_UP, minglar bo'sh joy bilan. */
public final class Money {

    private Money() {
    }

    public static String som(BigDecimal amount) {
        BigDecimal rounded = amount.setScale(0, RoundingMode.HALF_UP);
        return String.format(java.util.Locale.US, "%,d", rounded.longValueExact()).replace(',', ' ') + " so'm";
    }

    public static String qty(BigDecimal qty) {
        return qty.stripTrailingZeros().toPlainString();
    }
}
