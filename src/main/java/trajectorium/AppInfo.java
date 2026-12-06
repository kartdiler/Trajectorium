package trajectorium;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Название, версия и время сборки программы. */
public final class AppInfo {
    private AppInfo() {}

    public static final String NAME = "Trajectorium";
    private static final String DEV = "dev";
    private static final Properties PROPS = load();

    public static String version() {
        return clean(PROPS.getProperty("app.version"));
    }

    public static String builtAt() {
        String raw = PROPS.getProperty("app.built");
        return (raw == null || raw.isBlank() || raw.contains("${")) ? "-" : raw.trim();
    }

    public static String describe() {
        return NAME + " " + version() + " (Java " + System.getProperty("java.version") + ")";
    }

    static String clean(String raw) {
        return (raw == null || raw.isBlank() || raw.contains("${")) ? DEV : raw.trim();
    }

    private static Properties load() {
        Properties p = new Properties();
        try (InputStream in = AppInfo.class.getResourceAsStream("/app.properties")) {
            if (in != null) {
                p.load(in);
            }
        } catch (IOException ignored) {}
        return p;
    }
}
