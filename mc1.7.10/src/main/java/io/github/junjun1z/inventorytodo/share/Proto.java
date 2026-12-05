package io.github.junjun1z.inventorytodo.share;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * Sharing protocol: version number, JSON helpers and the compact payload format used for chat and the clipboard.
 * No Minecraft classes here (also used by the server logic and the offline tests). Only Gson API that exists in
 * Gson 2.2.4 (Minecraft 1.8.9) is used.
 */
public final class Proto {

    /** Compatibility number of the sharing protocol (not the mod version) */
    public static final int PROTO = 1;
    public static final String CHANNEL = "inventorytodo:share";
    /** Clipboard strings start with this */
    public static final String CLIP_PREFIX = "ITD" + PROTO + ":";
    public static final int MAX_NAME = 32;
    public static final int MAX_TEXT = 256;
    public static final int MAX_ITEM = 32768;
    public static final int MAX_TARGET = 999_999_999;
    /** Largest unpacked payload accepted (protects against zip bombs) */
    private static final int MAX_UNPACKED = 4 << 20;

    private static final Gson GSON = new Gson();
    private static final SecureRandom RNG = new SecureRandom();
    private static final String ID_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789";

    private Proto() {}

    // ------------------------------------------------------------------ JSON

    /** Parses a JSON object, or null */
    @SuppressWarnings("deprecation")
    public static JsonObject parse(String s) {
        if (s == null) return null;
        try {
            JsonElement el = new JsonParser().parse(s);
            return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static String json(JsonElement el) {
        return GSON.toJson(el);
    }

    /** New message object with its type */
    public static JsonObject msg(String type) {
        JsonObject o = new JsonObject();
        o.addProperty("t", type);
        return o;
    }

    public static String str(JsonObject o, String key, String def) {
        if (o == null || !o.has(key)) return def;
        JsonElement el = o.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return def;
        return el.getAsString();
    }

    public static int num(JsonObject o, String key, int def) {
        if (o == null || !o.has(key)) return def;
        try {
            return o.get(key)
                .getAsInt();
        } catch (Exception e) {
            return def;
        }
    }

    public static boolean bool(JsonObject o, String key, boolean def) {
        if (o == null || !o.has(key)) return def;
        try {
            return o.get(key)
                .getAsBoolean();
        } catch (Exception e) {
            return def;
        }
    }

    public static JsonArray arr(JsonObject o, String key) {
        if (o == null || !o.has(key)
            || !o.get(key)
                .isJsonArray())
            return new JsonArray();
        return o.getAsJsonArray(key);
    }

    public static JsonObject obj(JsonObject o, String key) {
        if (o == null || !o.has(key)
            || !o.get(key)
                .isJsonObject())
            return new JsonObject();
        return o.getAsJsonObject(key);
    }

    public static JsonArray strings(Iterable<String> values) {
        JsonArray a = new JsonArray();
        for (String v : values) a.add(new JsonPrimitive(v));
        return a;
    }

    public static JsonArray strings(String... values) {
        return strings(java.util.Arrays.asList(values));
    }

    // ------------------------------------------------------------------ rows

    /** Normalises a row from the network: limits text, goal and item data. Returns null if it is unusable. */
    public static JsonObject cleanRow(JsonElement el) {
        if (el == null || !el.isJsonObject()) return null;
        JsonObject o = el.getAsJsonObject();
        JsonObject r = new JsonObject();
        String id = str(o, "id", null);
        if (id != null && isId(id)) r.addProperty("id", id);
        r.addProperty("text", cleanText(str(o, "text", "")));
        r.addProperty("target", Math.max(0, Math.min(MAX_TARGET, num(o, "target", 0))));
        r.addProperty("done", bool(o, "done", false));
        String item = str(o, "item", null);
        if (item != null && item.length() <= MAX_ITEM) r.addProperty("item", item);
        String iid = str(o, "iid", null);
        if (iid != null && iid.length() <= 200) r.addProperty("iid", iid);
        if (bool(o, "op", false)) r.addProperty("op", true);
        return r;
    }

    public static String cleanText(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() && sb.length() < MAX_TEXT; i++) {
            char c = s.charAt(i);
            if (c >= 32 && c != 127) sb.append(c);
        }
        return sb.toString();
    }

    /** List / player name: no formatting codes or control characters, trimmed, at most 32 characters */
    public static String cleanName(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§') {
                i++;
                continue;
            }
            if (c >= 32 && c != 127 && c != '"') sb.append(c);
        }
        String r = sb.toString()
            .trim()
            .replaceAll("\\s+", " ");
        return r.length() > MAX_NAME ? r.substring(0, MAX_NAME)
            .trim() : r;
    }

    /** Splits rows into chunks of at most about this JSON size (packet limits) */
    public static java.util.List<JsonArray> chunks(JsonArray rows, int maxChars) {
        java.util.List<JsonArray> out = new java.util.ArrayList<>();
        JsonArray cur = new JsonArray();
        int size = 0;
        for (JsonElement el : rows) {
            int s = json(el).length() + 1;
            if (cur.size() > 0 && size + s > maxChars) {
                out.add(cur);
                cur = new JsonArray();
                size = 0;
            }
            cur.add(el);
            size += s;
        }
        out.add(cur);
        return out;
    }

    // ------------------------------------------------------------------ ids

    /** Random id such as {@code k3x9a0qz} */
    public static String newId() {
        return randomId(8);
    }

    public static String randomId(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) sb.append(ID_CHARS.charAt(RNG.nextInt(ID_CHARS.length())));
        return sb.toString();
    }

    public static boolean isId(String s) {
        if (s == null || s.isEmpty() || s.length() > 16) return false;
        for (int i = 0; i < s.length(); i++) if (ID_CHARS.indexOf(s.charAt(i)) < 0) return false;
        return true;
    }

    // ------------------------------------------------------------------ packed payloads

    /** gzip + base64url (no padding) */
    public static String pack(String text) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            GZIPOutputStream gz = new GZIPOutputStream(bos);
            gz.write(text.getBytes(StandardCharsets.UTF_8));
            gz.close();
            return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bos.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Inverse of {@link #pack}, or null if the data is broken */
    public static String unpack(String data) {
        if (data == null) return null;
        try {
            byte[] raw = Base64.getUrlDecoder()
                .decode(data.trim());
            return new String(gunzip(raw), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    public static byte[] gzip(byte[] raw) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            GZIPOutputStream gz = new GZIPOutputStream(bos);
            gz.write(raw);
            gz.close();
            return bos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] gunzip(byte[] raw) throws java.io.IOException {
        InputStream in = new GZIPInputStream(new ByteArrayInputStream(raw));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > MAX_UNPACKED) throw new java.io.IOException("payload too large");
        }
        return out.toByteArray();
    }

    /** Network message string -> bytes for the custom payload channel (gzip; client-to-server packets are small) */
    public static byte[] wire(String json) {
        return gzip(json.getBytes(StandardCharsets.UTF_8));
    }

    public static String unwire(byte[] data) {
        try {
            return new String(gunzip(data), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ clipboard

    /** Clipboard string for a list of rows ({@code ITD1:...}) */
    public static String clipboard(JsonArray rows) {
        JsonObject o = new JsonObject();
        o.addProperty("p", PROTO);
        o.add("rows", rows);
        return CLIP_PREFIX + pack(json(o));
    }

    /**
     * Reads a clipboard string.
     *
     * @return the payload object ({@code p}, {@code rows}); a payload with only {@code p} set when the string comes
     *         from a newer protocol; or null if it is not an Inventory ToDo list
     */
    public static JsonObject readClipboard(String s) {
        if (s == null) return null;
        s = s.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^ITD(\\d{1,3}):([A-Za-z0-9_\\-]+)$")
            .matcher(s);
        if (!m.matches()) return null;
        int p = Integer.parseInt(m.group(1));
        if (p > PROTO) {
            JsonObject o = new JsonObject();
            o.addProperty("p", p);
            return o;
        }
        JsonObject o = parse(unpack(m.group(2)));
        if (o == null || !o.has("rows")) return null;
        return o;
    }
}
