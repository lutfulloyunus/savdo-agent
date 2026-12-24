package uz.savdo.agent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Sozlamalar: avval muhit o'zgaruvchisi, keyin joriy papkadagi .env fayli.
 * .env git'ga yuklanmaydi (.gitignore), namunasi .env.example da.
 */
public final class Config {

    private final Map<String, String> file = new HashMap<>();

    public Config(Path envFile) {
        if (Files.exists(envFile)) {
            try {
                for (String line : Files.readAllLines(envFile)) {
                    String l = line.strip();
                    if (l.isEmpty() || l.startsWith("#") || !l.contains("=")) {
                        continue;
                    }
                    int eq = l.indexOf('=');
                    String value = l.substring(eq + 1).strip();
                    if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"")
                            || value.startsWith("'") && value.endsWith("'"))) {
                        value = value.substring(1, value.length() - 1);
                    }
                    file.put(l.substring(0, eq).strip(), value);
                }
            } catch (IOException e) {
                throw new IllegalStateException(".env o'qilmadi", e);
            }
        }
    }

    public String get(String key, String defaultValue) {
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) {
            return env;
        }
        String value = file.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    public String get(String key) {
        return get(key, null);
    }
}
