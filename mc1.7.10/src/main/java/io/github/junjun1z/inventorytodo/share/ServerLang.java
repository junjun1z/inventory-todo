package io.github.junjun1z.inventorytodo.share;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * English texts on the server (console, command blocks, players without the mod): read from the mod's own
 * en_us language file. Arguments starting with {@link #KEY} are translated too ({@code @@key|arg|arg}).
 */
public final class ServerLang {

    public static final String KEY = "@@";
    private static Map<String, String> en;

    private ServerLang() {}

    private static synchronized Map<String, String> en() {
        if (en != null) return en;
        Map<String, String> m = new HashMap<>();
        String[] files = { "en_us.json", "en_us.lang", "en_US.lang" };
        for (String f : files) {
            try (InputStream in = ServerLang.class.getResourceAsStream("/assets/inventorytodo/lang/" + f)) {
                if (in == null) continue;
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                if (f.endsWith(".json")) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line)
                        .append('\n');
                    JsonObject o = Proto.parse(sb.toString());
                    if (o != null) for (Map.Entry<String, JsonElement> e : o.entrySet()) m.put(
                        e.getKey(),
                        e.getValue()
                            .getAsString());
                } else {
                    String line;
                    while ((line = r.readLine()) != null) {
                        int eq = line.indexOf('=');
                        if (eq > 0 && !line.startsWith("#")) m.put(line.substring(0, eq), line.substring(eq + 1));
                    }
                }
                if (!m.isEmpty()) break;
            } catch (Exception ignored) {}
        }
        en = m;
        return m;
    }

    /** Nested key argument: {@code @@key|arg|arg} */
    public static String nested(String key, String... args) {
        StringBuilder sb = new StringBuilder(KEY).append(key);
        for (String a : args) sb.append('|')
            .append(a == null ? "" : a.replace("|", "/"));
        return sb.toString();
    }

    /** English text of a key with arguments */
    public static String tr(String key, Object... args) {
        return format(en().get(key), key, args);
    }

    /** Formats a translated pattern; nested key arguments are resolved with {@code lookup} */
    public static String format(String pattern, String key, Object[] args) {
        if (pattern == null) pattern = key;
        Object[] a = new Object[args.length];
        for (int i = 0; i < args.length; i++) a[i] = resolve(args[i], null);
        try {
            return String.format(pattern, a);
        } catch (Exception e) {
            return pattern;
        }
    }

    /** Resolves a nested key argument with a translator (null = English) */
    public static Object resolve(Object arg, Translator t) {
        if (!(arg instanceof String) || !((String) arg).startsWith(KEY)) return arg;
        String[] parts = ((String) arg).substring(KEY.length())
            .split("\\|", -1);
        Object[] sub = new Object[parts.length - 1];
        System.arraycopy(parts, 1, sub, 0, sub.length);
        return t == null ? tr(parts[0], sub) : t.tr(parts[0], sub);
    }

    public interface Translator {

        String tr(String key, Object... args);
    }
}
