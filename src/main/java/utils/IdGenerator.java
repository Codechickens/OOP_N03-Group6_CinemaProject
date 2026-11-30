package utils;

import java.util.Locale;
import java.util.UUID;

/** Collision-resistant IDs that always fit the database VARCHAR(36) columns. */
public final class IdGenerator {
    private IdGenerator() {
    }

    public static String generateId(String prefix) {
        String cleanPrefix = prefix == null ? "ID" : prefix.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (cleanPrefix.isEmpty()) {
            cleanPrefix = "ID";
        }
        // 3-char prefix + '-' + 32 hex chars = 36 characters.
        if (cleanPrefix.length() > 3) {
            cleanPrefix = cleanPrefix.substring(0, 3);
        }
        return cleanPrefix + "-" + UUID.randomUUID().toString().replace("-", "");
    }
}
