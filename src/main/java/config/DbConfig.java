package config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Single source of database and application configuration, shared by the web
 * app and the Swing desktop app. Values are read from application.properties
 * and may be overridden by environment variables or JVM system properties.
 */
public final class DbConfig {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}:]+)(?::([^}]*))?\\}");
    private static final Properties PROPS = loadProperties();

    private DbConfig() {
    }

    public static String dbUrl() {
        return required("cinepro.db.url");
    }

    public static String dbUser() {
        return required("cinepro.db.user");
    }

    public static String dbPassword() {
        String value = get("cinepro.db.password");
        return value == null ? "" : value;
    }

    public static boolean autoInit() {
        return !"false".equalsIgnoreCase(get("cinepro.db.auto-init"));
    }

    /** Resolved human-friendly description used in log messages and the desktop UI. */
    public static String dbDescription() {
        String url = dbUrl();
        int question = url.indexOf('?');
        if (question > 0) {
            url = url.substring(0, question);
        }
        return url.replace("jdbc:mysql://", "MySQL @ ");
    }

    public static String get(String key) {
        String systemValue = System.getProperty(key);
        if (systemValue != null && !systemValue.isBlank()) {
            return systemValue.trim();
        }
        String raw = PROPS.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return resolve(raw.trim());
    }

    private static String required(String key) {
        String value = get(key);
        if (value == null) {
            throw new IllegalStateException("Missing configuration: " + key);
        }
        return value;
    }

    /** Expands ${ENV_VAR:default} expressions using env vars, then system properties. */
    private static String resolve(String value) {
        Matcher matcher = PLACEHOLDER.matcher(value);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String name = matcher.group(1).trim();
            String fallback = matcher.group(2) == null ? "" : matcher.group(2);
            String resolved = firstNonBlank(
                    System.getProperty(name),
                    System.getenv(name),
                    System.getenv(name.replace('.', '_').toUpperCase(Locale.ROOT)),
                    fallback);
            matcher.appendReplacement(result, Matcher.quoteReplacement(resolved));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static Properties loadProperties() {
        Properties props = new Properties();
        try (InputStream in = DbConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            System.err.println("[CinePro] Could not read application.properties: " + e.getMessage());
        }
        return props;
    }
}
