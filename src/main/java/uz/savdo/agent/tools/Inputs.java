package uz.savdo.agent.tools;

import java.math.BigDecimal;
import java.util.Map;

/** Claude yuborgan kiritmani o'qish va chegaralarini tekshirish. */
final class Inputs {

    private Inputs() {
    }

    static int intIn(Map<String, Object> input, String key, int defaultValue, int min, int max) {
        Object raw = input.get(key);
        if (raw == null) {
            return defaultValue;
        }
        int value;
        if (raw instanceof Number n) {
            if (n.doubleValue() != Math.floor(n.doubleValue())) {
                throw new IllegalArgumentException(key + " butun son bo'lishi kerak");
            }
            value = n.intValue();
        } else {
            try {
                value = Integer.parseInt(raw.toString().trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(key + " butun son bo'lishi kerak");
            }
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException(key + " " + min + " dan " + max + " gacha bo'lishi kerak");
        }
        return value;
    }

    static String text(Map<String, Object> input, String key) {
        Object raw = input.get(key);
        if (raw == null || raw.toString().isBlank()) {
            throw new IllegalArgumentException(key + " majburiy");
        }
        return raw.toString().trim();
    }

    static BigDecimal positiveDecimal(Map<String, Object> input, String key) {
        Object raw = input.get(key);
        if (raw == null) {
            throw new IllegalArgumentException(key + " majburiy");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(raw.toString().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " son bo'lishi kerak");
        }
        if (value.signum() <= 0) {
            throw new IllegalArgumentException(key + " musbat bo'lishi kerak");
        }
        return value;
    }
}
