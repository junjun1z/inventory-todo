package io.github.junjun1z.inventorytodo.devtest;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import io.github.junjun1z.inventorytodo.share.ShareServer;

/**
 * Server-side development hook (self-test builds only, started when config/inventorytodo/selftest_server.flag
 * exists): every shared list gets a fake online member "Bot" that has half of each goal, so multi-member counting,
 * the members line and the tooltip breakdown can be tested with one account.
 */
public final class ServerDev {

    public static final UUID BOT = UUID.nameUUIDFromBytes("inventorytodo-bot".getBytes());

    private ServerDev() {}

    public static void start(ShareServer server) {
        ShareServer.devHook = (s, listId) -> {
            Map<String, Integer> counts = new HashMap<>();
            for (Map.Entry<String, Integer> e : s.devRows(listId)
                .entrySet()) counts.put(e.getKey(), e.getValue() > 0 ? Math.max(1, e.getValue() / 2) : 3);
            s.devFakeMember(listId, BOT, "Bot", counts);
        };
        System.out.println("[Inventory ToDo] server self-test hook: fake member Bot");
    }
}
