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

## Remaining
- 1.7.10 (mc1.7.10/): NOT STARTED. Its TodoPanel/TodoStore/TodoEntry are a separate older implementation (1355-line
  panel, no core/Mc layer), so the port means: copy share/* (Proto, Rows, ChatShare, Commands, ShareClient,
  ShareServer) and adapt their Core/Mc/TodoStore/Settings references to the 1.7.10 classes (or add a small Mc-like
  shim), give TodoEntry an id, port the panel additions from modern core/TodoPanel (selection mode, generalized
  context menu, prompt view, list switcher, members line, tooltip breakdown, settings block list), FML event channel
  + ClientCommandHandler like 1.12.2 (see loaders/forge_rfg/1.12.2 ForgeShare/ForgeClientShare/ForgeClient split),
  @Mod no longer client-only, regenerate .lang with tools/translations.py (without --json). Self-test: copy
  devtools/SelfTestMod.java into src temporarily (remove afterwards); NEI interface methods must stay explicit.
- MP done: Fabric 26.3 (share-mp PASS, share-nomod PASS, client without the mod joins PASS), NeoForge 1.21.1
  (share-mp PASS, share-nomod PASS, client without mod joins PASS), Forge 1.12.2 dedicated (loads on the server,
  shared lists with Bot PASS, nomod PASS except the known pre-1.13 self-whisper/fixture limits, client without mod
  joins PASS). Not done: Forge 1.16.5 / 1.20.1 servers.
- Release build: ./gradlew collectJars -> 62 jars in modern/build/dist (+ the 1.7.10 jar = 63). A first parallel run
  had transient remapJar failures on the Fabric targets; a rerun succeeded without changes.
- Whisper send/receive between two real players on <=1.12 (self /msg is refused there, so only shared lists were
  verified in SP).

## Tools (scratchpad, recreate if lost)
- addshare.py (McImpl sharing block generator), refclick.py (chatCommandAt refactor), devshare.py (devtest methods),
  st.sh <instance> <jar> [flag] [server] (self-test runner; uses saves/invtodo_share via --world if present).
- Test instances without a world: copy saves/invtodo_share from InvTodoTest_1.20.1_Forge (delete its data/inventorytodo).
