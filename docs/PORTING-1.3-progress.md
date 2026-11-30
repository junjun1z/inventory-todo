# Porting 1.3 sharing to all versions - progress

Reference: 1.20.1 Forge (phase 1). Spec: docs/SHARING-1.3.md.

## Findings
- Fabric API is already a REQUIRED dependency on Fabric 1.16.5+ (fabric.mod.json depends "fabric"/"fabric-api",
  and the entrypoints use Fabric API events). Only Fabric 1.14.4 / 1.15.2 / 1.16.1 are Fabric-API-free (mixins).
  So on 1.16.5+ sharing uses Fabric API (networking, client commands, message events) directly.
- Fabric API client commands also catch clicked chat commands (`/invtodo _import ...`), no extra hook needed
  (verified 26.3, 1.21.5).
- 26.x (one source for 26.1.2/26.2/26.3): chat is Minecraft.gui.hud.getChat() (26.2+) or gui.getChat() (26.1),
  reflective `McImpl.chatComponent()`; local lines via addClientSystemMessage; Fabric API 26.x renamed
  playC2S/playS2C -> serverboundPlay/clientboundPlay and ClientCommandManager -> ClientCommands.
- McImpl: `chatCommandAt(x, y)` (run-command under the mouse) + `chatClick` (runs it if ours); devtest
  `findChatButton` uses chatCommandAt. `Commands.intercept(cmd, all)` = shared outgoing-command hook.
- `ShareClient.noNetworkKey` = translation key shown instead of "server needs the mod" when the client has no
  networking (`inventorytodo.share.need_fabric_api`, new key, 10 languages).

## Done (built + tested)
| family | targets | SP share test |
| --- | --- | --- |
| Fabric 1.20.5+ | 1.20.6 ... 26.3 | 26.3, 1.21.5 PASS |
| Fabric 1.16.5-1.20.4 | old Fabric API networking (ResourceLocation channel); v2 commands 1.19+, v1 commands 1.16.5-1.18.2; chat: message events 1.19.3+, ChatComponentMixin 1.19.2, GuiChatMixin 1.16.5-1.18.2 | 1.18.2 PASS (1.19.2 run hung at startup, retry) |
| Fabric 1.14.4-1.16.1 | LocalPlayerMixin commands, GuiChatMixin, Fabric API networking-v0 loaded conditionally, PlayerListMixin logout | 1.14.4, 1.16.1 PASS |
| NeoForge | 1.20.4 (20.4 payload API), 1.20.6-26.3 (RegisterPayloadHandlersEvent optional; 21.8+ client handler via RegisterClientPayloadHandlersEvent, ClientPacketDistributor) | 26.3, 1.21.11, 1.21.1, 1.20.4 PASS |
| Forge 1.17.1-1.20.1 | SimpleChannel; 1.17.1 commands via ClientChatEvent (no client command API) | 1.17.1, 1.19.2 PASS |
| forge7 1.20.6-26.3, forge7_srg 1.20.2/1.20.4 | ChannelBuilder.optional SimpleChannel; EB7 BUS style for 1.21.6+. Old-bus (EventBus 6) builds: ServerStartedEvent never reached our listener on Forge 52, so the share server also starts from the first server tick (ensureStarted) | 26.3, 1.21.1, 1.20.4 PASS |
| Forge 1.14.4-1.16.5 (forge_arch) | SimpleChannel (fml.network); commands via ClientChatEvent (no client command API); 1.14/1.15 have no channel presence check: client always sends hello, server only sends to players that said hello | 1.16.5, 1.14.4 PASS |
| Forge 1.12.2 (rfg) + 1.8.9-1.11.2 (forge_uni) | @Mod split: side-safe InventoryTodoForge (clientSideOnly=false, acceptableRemoteVersions *) + ForgeClient (client only); FMLEventChannel "inventorytodo", hello-based presence; ClientCommandHandler command (typed + clicked); ClientChatReceivedEvent hiding | 1.12.2: shared lists PASS; whisper send can't be self-tested (1.12 refuses /msg to yourself) |

FIXED (pre-existing bug): 1.11.2 and 1.12.2 jars had lower-case .lang names but no pack.mcmeta, so Minecraft treated
the mod as an old format-2 pack and never found en_us.lang: NO translations on 1.11.x/1.12.x since at least 1.2.x
(old screenshots show raw keys). Added pack.mcmeta with pack_format 3 -> translations work (1.12.2 verified).
1.8.9 SP share test: shared lists PASS. Old-version SP failures that are test limitations: one fixture item does not
exist (11/12 rows) and /msg to yourself is refused before 1.13, so whisper receive/import can't be self-tested.

NOTE: Fabric API is a REQUIRED dependency on ALL Fabric targets (1.14.4-1.19.2 depend on "fabric", newer on
"fabric-api"); the "need_fabric_api" message is therefore currently unreachable (kept for 1.14.4-1.16.1 code path).

## Status: DONE (all 63 jars built; the in-game tests below passed)

Release build: `cd modern && ./gradlew collectJars` -> 62 jars in modern/build/dist (no devtest classes inside), plus
`cd mc1.7.10 && ./gradlew assemble` (JDK 17) -> mc1.7.10/build/libs = 63. Offline `:1.20.1-forge:shareTest -Pselftest` PASS.

| family | targets | SP share test | multiplayer (dedicated server) |
| --- | --- | --- | --- |
| Fabric 1.20.5+ | 1.20.6 ... 26.3 | 26.3, 1.21.5 PASS | 26.3: share-mp, share-nomod, client without the mod joins PASS |
| Fabric 1.16.5-1.20.4 | 1.16.5 ... 1.20.4 | 1.18.2 PASS | - |
| Fabric 1.14.4-1.16.1 | 1.14.4, 1.15.2, 1.16.1 | 1.14.4, 1.16.1 PASS | - |
| NeoForge | 1.20.4, 1.20.6 ... 26.3 | 26.3, 1.21.11, 1.21.1, 1.20.4 PASS | 1.21.1: share-mp, share-nomod, client without the mod joins PASS |
| Forge 1.17.1-1.20.1 | 1.17.1 ... 1.20.1 | 1.17.1, 1.19.2 PASS | 1.20.1: share-mp PASS, share-nomod PASS |
| forge7 / forge7_srg | 1.20.2 ... 26.3 | 26.3, 1.21.1, 1.20.4 PASS | - |
| Forge 1.14.4-1.16.5 | 1.14.4, 1.15.2, 1.16.5 | 1.16.5, 1.14.4 PASS | 1.16.5: share-mp PASS, share-nomod PASS |
| Forge 1.8.9-1.12.2 | 1.8.9, 1.9.4, 1.10.2, 1.11.2, 1.12.2 | 1.12.2, 1.8.9 shared lists PASS (self /msg refused before 1.13) | 1.12.2: shared lists, nomod, client without the mod joins PASS |
| Forge 1.7.10 (mc1.7.10/) | 1.7.10 | Forge only + original NEI: share PASS (69 checks) and the old self-test PASS | share-mp PASS, share-nomod PASS, client without the mod joins PASS |

1.7.10 port (mc1.7.10/)
- share/* is a copy of the modern common package (spotless-formatted; imports point at the 1.7.10 TodoEntry /
  TodoStore). A small shim package `core` (Core, Mc, Settings, Log) gives it what it needs; Mc is a class, items are
  ItemStacks. Keep the copy in sync when the common share code changes.
- Item data: plain stacks are sent as "modid:name[:meta]", stacks with NBT as "nbt64:<gzip NBT, Base64>" (registry
  name inside). registryId adds ":meta" when the damage is not 0 (1.8-1.12 stackById understands it).
- Networking: ShareNet (server safe: FML event channel "inventorytodo", hello based presence, messages queued and
  handled in the server / client tick), ClientShare (client tick, ClientChatReceivedEvent hiding, ClientCommandHandler
  /invtodo + /itodo; clicked chat buttons go through GuiChat.func_146403_a -> ClientCommandHandler). @Mod stays
  acceptableRemoteVersions "*"; init registers the channel on both sides, server start/stop events run ShareServer.
- Settings: 1.7.10 has no settings page, so "chat message when a shared row is done" and the block list are in the
  Forge config (Mods > Config: chatOnSharedDone, blockedPlayers); /invtodo unblock also works.
- Panel: generalized menus, selection mode, prompts, title click = list switcher, members line, share footer button,
  breakdown tooltip; the old panel had no row menu, so right-click on a row's text opens a small one (send / copy /
  add to shared list). NEI interface methods untouched (still all explicit).
- Self-test: devtools/ShareSelfTestMod.java (flag text "share" / "share-mp" / "share-nomod"; SP creates the world
  invtodo_share17 and sets ShareServer.devHook for the fake member Bot; Bot is also faked in the client tab list).
  SelfTestMod.java skips when the flag contains "share". Build: copy both into src, assemble, take the jar, REMOVE
  them from src (scratchpad b17.sh does this).

FIXED during the final pass
- Whisper lines were 256 characters on every version, but before 1.11 the client cuts chat lines at 100 characters
  (sends would arrive broken). ChatShare.maxCommand is now settable: 99 on 1.7.10 and Forge 1.8.9 / 1.9.4 / 1.10.2.
  1.7.10: 3 rows = 5 lines, the dedicated server got them all without a kick.
- Long shared list names hid the "done/total" count in the header; the name is now shortened instead (all versions).

Notes for multiplayer test runs
- share-mp needs `config/inventorytodo/selftest_server.flag` on the dedicated server (fake member Bot), modern only.
- server-forge-1.16.5 has no start.sh: one was created for the run (Java 8, forge-1.16.5-36.2.34.jar) and removed again.
- Each run deleted config/inventorytodo and world/data/inventorytodo on the server afterwards. The worlds' level.dat
  now remember that inventorytodo was loaded once (FML/Forge log a "missing mod" line on the next start; harmless).

Known limits (unchanged)
- Whisper send/receive between two real players on <=1.12 was not tested with two accounts (self /msg is refused
  before 1.13); 1.7.10 covers it with server-injected whispers from Bot and a send to a missing player.

## Tools (scratchpad, recreate if lost)
- b17.sh (1.7.10 self-test jar build: copies the devtools tests into src, builds, removes them), mp.sh <server dir>
  <port> <instance> <jar> (share-mp with selftest_server.flag, then share-nomod, then server cleanup).
- addshare.py (McImpl sharing block generator), refclick.py (chatCommandAt refactor), devshare.py (devtest methods),
  st.sh <instance> <jar> [flag] [server] (self-test runner; uses saves/invtodo_share via --world if present).
- Test instances without a world: copy saves/invtodo_share from InvTodoTest_1.20.1_Forge (delete its data/inventorytodo).

## Movable HUD (1.3, after sharing)
- HUD is ON by default for new installs (modern `Settings.hudEnabled`; 1.7.10 `TodoConfig.hudEnabled` already was).
- While a container screen is open the panel's render hook draws a ghost of the HUD ("HUD - drag to move", dashed
  outline) at its real position; a left click on it (outside the panel, nothing held) drags it. The panel wins where
  both overlap. No loader changes: everything goes through TodoPanel's render / mouseClicked / mouseReleased.
- New HUD position "Free" (`HudPos.FREE`; 1.7.10 `hudAnchor=FREE`). Dragging switches to it. Stored as fractions of
  the free space (`hudFreeX/Y` = x / (screenW - hudW)), so a HUD at an edge stays at that edge when the resolution,
  GUI scale or HUD size changes; clamped on screen.
- Strings: tools/translations_hud.py (hud_pos.free, hud.ghost, help.hud_drag; both outputs).
- Self-test: real-mouse HUD drag (press / move / release, panel-overlap, click outside); without a working Robot the
  same through the input entry points. Screenshots selftest_hud_ghost*.png / selftest_hud*.png (+ _ja).
