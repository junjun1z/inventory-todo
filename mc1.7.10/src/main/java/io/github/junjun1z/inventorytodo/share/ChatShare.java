package io.github.junjun1z.inventorytodo.share;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Sending lists through whispers ({@code /msg}): splits a payload into readable chat lines, sends them one per second
 * and puts received lines back together. No Minecraft classes (tested offline).
 */
public final class ChatShare {

    /** Readable for players without the mod */
    public static final String MARKER = "[Inventory ToDo list - needs the mod]";
    public static final int MAX_LINES = 20;
    public static final int MAX_ROWS = 10;
    /** Longest command the server accepts (without the slash); 99 before 1.11 (chat lines were cut at 100) */
    public static int maxCommand = 256;
    static final long LINE_INTERVAL_MS = 1000;
    static final long PARTIAL_TIMEOUT_MS = 120_000;

    static final Pattern LINE = Pattern
        .compile(Pattern.quote(MARKER) + " ITD(\\d{1,3}) ([a-z0-9]{1,12}) (\\d{1,2})/(\\d{1,2}) ([A-Za-z0-9_\\-]+)");

    /** What a finished transfer delivers */
    public interface Listener {

        /** A complete list arrived ({@code payload} has p and rows) */
        void received(String sender, String msgId, JsonObject payload);

        /** A list from a newer protocol arrived */
        void tooNew(String sender, int proto);
    }

    private static final class Partial {

        final String[] parts;
        final int proto;
        String sender;
        final long started;
        int have;

        Partial(int n, int proto, long now) {
            parts = new String[n];
            this.proto = proto;
            started = now;
        }
    }

    private final Listener listener;
    private final Deque<String> queue = new ArrayDeque<>();
    private long lastSent;
    /** msgId -> recipient of the lists I sent (to hide my own echo) */
    private final Map<String, String> sent = new LinkedHashMap<>();
    private final Map<String, Partial> partial = new HashMap<>();
    private final Map<String, Long> finished = new LinkedHashMap<>();

    public ChatShare(Listener listener) {
        this.listener = listener;
    }

    // ------------------------------------------------------------------ encoding

    /** Data characters that fit in one line to this recipient */
    static int dataPerLine(String recipient, String msgId) {
        String head = MARKER + " ITD" + Proto.PROTO + " " + msgId + " " + MAX_LINES + "/" + MAX_LINES + " ";
        return maxCommand - ("msg " + recipient + " ").length() - head.length();
    }

    /**
     * Builds the chat lines (without the {@code msg <player>} part) for these rows.
     *
     * @return the lines, or null if the list does not fit into {@link #MAX_LINES} lines
     */
    public static List<String> encode(JsonArray rows, String recipient, String msgId) {
        JsonObject o = new JsonObject();
        o.addProperty("p", Proto.PROTO);
        o.add("rows", rows);
        String data = Proto.pack(Proto.json(o));
        int per = dataPerLine(recipient, msgId);
        int n = (data.length() + per - 1) / per;
        if (n > MAX_LINES || per < 20) return null;
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String chunk = data.substring(i * per, Math.min(data.length(), (i + 1) * per));
            lines.add(MARKER + " ITD" + Proto.PROTO + " " + msgId + " " + (i + 1) + "/" + n + " " + chunk);
        }
        return lines;
    }

    // ------------------------------------------------------------------ sending

    /**
     * Queues a list for a player.
     *
     * @return number of lines, or -1 if it is too large
     */
    public int send(String recipient, JsonArray rows) {
        String msgId = Proto.randomId(6);
        List<String> lines = encode(rows, recipient, msgId);
        if (lines == null) return -1;
        sent.put(msgId, recipient);
        while (sent.size() > 50) {
            Iterator<String> it = sent.keySet()
                .iterator();
            it.next();
            it.remove();
        }
        for (String l : lines) queue.add("msg " + recipient + " " + l);
        return lines.size();
    }

    /** Lines still waiting to be sent */
    public int pending() {
        return queue.size();
    }

    /** Sends the next queued line when a second has passed. {@code sink} returns false if it could not send. */
    public void tick(long now, java.util.function.Predicate<String> sink) {
        if (queue.isEmpty() || now - lastSent < LINE_INTERVAL_MS) return;
        String cmd = queue.poll();
        lastSent = now;
        if (!sink.test(cmd)) queue.clear();
    }

    public void clear() {
        queue.clear();
        partial.clear();
    }

    // ------------------------------------------------------------------ receiving

    /**
     * Looks at a chat line.
     *
     * @param sender name of the sending player if known (null for system messages)
     * @param me     my own name
     * @param online online player names (to find the sender in plain system messages)
     * @return true if the line belongs to a transfer and must be hidden
     */
    public boolean onLine(String text, String sender, String me, List<String> online, long now) {
        if (text == null || text.indexOf(MARKER) < 0) return false;
        Matcher m = LINE.matcher(text);
        if (!m.find()) return false;
        int proto = Integer.parseInt(m.group(1));
        String id = m.group(2);
        int i = Integer.parseInt(m.group(3)), n = Integer.parseInt(m.group(4));
        String data = m.group(5);
        if (n < 1 || n > MAX_LINES || i < 1 || i > n) return true;
        String recipient = sent.get(id);
        if (recipient != null && (me == null || !recipient.equalsIgnoreCase(me))) return true; // my own echo
        if (finished.containsKey(id)) return true;
        expire(now);
        if (sender == null) sender = guessSender(text.substring(0, m.start()), me, online);
        if (proto > Proto.PROTO) {
            finished.put(id, now);
            listener.tooNew(sender, proto);
            return true;
        }
        Partial p = partial.get(id);
        if (p == null || p.parts.length != n) {
            p = new Partial(n, proto, now);
            partial.put(id, p);
        }
        if (p.sender == null) p.sender = sender;
        if (p.parts[i - 1] == null) {
            p.parts[i - 1] = data;
            p.have++;
        }
        if (p.have < n) return true;
        partial.remove(id);
        finished.put(id, now);
        StringBuilder sb = new StringBuilder();
        for (String s : p.parts) sb.append(s);
        JsonObject payload = Proto.parse(Proto.unpack(sb.toString()));
        if (payload != null && payload.has("rows")) listener.received(p.sender == null ? "?" : p.sender, id, payload);
        return true;
    }

    private void expire(long now) {
        Iterator<Map.Entry<String, Partial>> it = partial.entrySet()
            .iterator();
        while (it.hasNext()) if (now - it.next()
            .getValue().started > PARTIAL_TIMEOUT_MS) it.remove();
        Iterator<Map.Entry<String, Long>> it2 = finished.entrySet()
            .iterator();
        while (it2.hasNext()) if (now - it2.next()
            .getValue() > 10 * PARTIAL_TIMEOUT_MS) it2.remove();
    }

    /** Finds the one online player (other than me) whose name appears in the text before the marker */
    static String guessSender(String prefix, String me, List<String> online) {
        if (online == null) return null;
        String found = null;
        for (String name : online) {
            if (name == null || name.isEmpty() || name.equalsIgnoreCase(me)) continue;
            Matcher m = Pattern.compile("(^|[^A-Za-z0-9_])" + Pattern.quote(name) + "($|[^A-Za-z0-9_])")
                .matcher(prefix);
            if (m.find()) {
                if (found != null) return null;
                found = name;
            }
        }
        if (found == null && me != null && prefix.contains(me)) return me;
        return found;
    }
}
