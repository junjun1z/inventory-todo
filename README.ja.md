<p align="center"><img src="docs/icon_128.png" alt="Inventory ToDo のアイコン" width="128"></p>

<h1 align="center">Inventory ToDo</h1>

<p align="center">
インベントリの横に出せる ToDo リスト。メモとアイテムの目標数を書いておくと、集めた数が自動で増えていきます。友達と共有もできます。<br>
<a href="https://modrinth.com/mod/inventory-todo">Modrinth</a> ·
<a href="https://www.curseforge.com/minecraft/mc-mods/inventory-todo">CurseForge</a> ·
<a href="README.md">English</a>
</p>

> **どんな modpack・どんな mod 構成でもそのまま使えます（前提 mod 不要）。**
> Forge・Fabric・NeoForge に対応し、1.7.10 から最新バージョンまで使えます。レシピビューアー（NEI / JEI / EMI / REI）は、入っていれば連携する任意の機能です。（Fabric 版は多くの Fabric mod と同じく Fabric API を使います。）

<p align="center"><img src="https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/hero-v2.gif" alt="Inventory ToDo の動作：アイテム目標の追加、ホイールで目標数を変更、プレイ中は HUD でカウント、達成した行にチェック" width="800"></p>

<p align="center"><img src="https://raw.githubusercontent.com/junjun1z/inventory-todo/main/docs/share-v2.gif" alt="2 人で 1 つの共有リスト：Alex がチェストに鉄インゴットを入れると HUD の共有目標が増え、行にカーソルを合わせると誰が何個持ってきたかが分かる" width="800"></p>

**動画:** [紹介動画を YouTube で見る](https://youtu.be/wbStnT5S_GQ) · [junjun Lab チャンネルのほかの動画](https://www.youtube.com/@junjun_lab)

## できること

- **友達とリストを共有** — チームの共有リストでは、みんなの持っているアイテムが同じ目標にまとめて数えられます（行にカーソルを合わせると誰が何個か分かります）。招待はワンクリック、ほかのプレイヤーへ行を送ることもできます。送る・コピーはどのサーバーでも使えます。共有リストはサーバーにもこの mod が必要です。
- **メモとアイテム目標を 1 つのリストに** — 何でも書けるメモと、「鉄インゴット 64 個」のようなアイテム目標を並べて管理できます。
- **所持数を自動でカウント** — インベントリの中身から `[32/64]` のように表示し、目標に届くと自動でチェック（打ち消し線）が付きます。
- **アイテムの追加がすぐできる** — インベントリで Alt+クリック、アイテムを持ってパネルをクリック、名前や ID で検索（日本語でも英語名でも検索可）、レシピビューアーからドラッグ＆ドロップ。
- **目標数をすばやく変更** — ホイール（Shift で ±16、Ctrl で ±64）、クリックで数値入力、右クリックで今の所持数を目標にする。
- **邪魔にならない** — インベントリ追従・画面左端に固定・好きな位置にドラッグ、の 3 つの配置。最小化すると残りの件数だけを表示します。
- **HUD 表示** — インベントリを閉じていても未完了の項目を画面に表示（初期状態でオン、キーで切り替え）。インベントリを開いている間はドラッグで好きな位置に動かせます。背景は半透明かなしを選べます。
- **レシピの材料を自動追加** — アイテムのアイコンをCtrl+クリックすると、作業台レシピの材料を「あと必要な数」に合わせて追加。
- **開いているチェストの中身も数える** — チェストなどを開いているときは、その中身も合算（設定で切替可）。
- **ワールド別リスト／全ワールド共通リスト**、**キー割り当て**、メタ値・NBT まで区別した正確なカウント、**10 言語対応**。

### 共有（1.3 の新機能）

<p align="center"><img src="docs/share-select.png" alt="選択モード：行にチェックを付けて、送る・コピー・共有リストに追加" width="640"></p>

- **ほかのプレイヤーに行を送る** — どのサーバーでも使えます（サーバーに mod がなくても OK）。選択モードで行にチェックを付けるか、行を右クリックして、オンラインのプレイヤーを選びます。1 回に 10 行まで、ささやき（/msg）で届きます。受け取った側は **[取り込む]** を押したときだけ追加されます（自動では追加されません）。プレイヤーをブロックすることもできます。
- **クリップボードでコピー／取り込み** — 行数の制限なし。テキストなので、どこにでも貼り付けられます。
- **共有リスト** — サーバーにもこの mod が入っているときに使えます。プレイヤーを招待して全員で編集でき、アイテムの所持数はオンラインのメンバー全員の合計で数えます。行にマウスを乗せると、誰が何個持っているかが分かります。メンバー行でオンライン状態を表示し、オーナーは名前の変更・メンバーの削除・オーナーの譲渡・解散ができます。
- **コマンド** — `/invtodo`（別名 `/itodo`）：`help`、`sharelist create | invite | accept | decline | leave | kick | disband | owner | list`、`switch personal | sharelist <名前> | oplist <名前> | <名前>`、`block` / `unblock <プレイヤー>`、`show`。Forge 1.14〜1.17.1 と Fabric 1.14〜1.16.1 では、コマンドは使えますが Tab 補完はありません。

<p align="center"><img src="docs/share-shared-list.png" alt="共有リスト：マウスを乗せると各プレイヤーの所持数が分かる" width="640"></p>

### サーバーの OP・マップ制作者向け（1.4 の新機能）

- **OP・コマンドブロック用コマンド**（サーバーに mod が必要）：`/invtodo opadd <対象> item|text|chest ...` で行を追加（チェストのアイテムは目標数に、名前付きの紙はテキスト行に。`once`・`silent`）、`opremove`、`opclear`、`opdone` / `opundone`（クエストの完了）、`opview`、`opcheck`（コンパレーター用に行を数える）、`opswitch`、`oplist ...`（所有者のないサーバーのリスト。`createfor @a Quest-` でプレイヤーごとに 1 つ、対象は `oplistfor Quest- @p`）。
- **パネルのタブ**（自分・共有・サーバー）と、見出し付きの HUD・**ピン留めしたリスト**（複数を縦に表示）。
- **OP の行**には鍵のマークが付き、初期設定では達成するまでプレイヤーは削除・編集・チェックできません。
- **ゲーム内のサーバー設定**：`/invtodo opconfig` で設定画面（mod の必須化、読み取り専用、個人リストのオフ、OP の行のルール、サーバーのリストを HUD に固定、タブ名、上限）。ワールドに保存されるので、配布マップも設定ごと配れます。
- **プレイヤー用コマンド**（OP 不要）：`/invtodo add item|text|chest`、`remove`、`clear [done]`、`show`。
- 手順つきのガイド：[サーバーの OP・マップ制作者向け](https://junjun-lab.vercel.app/inventory-todo/ja/guide/admins)

### クライアントとサーバー

- **クライアント：必須。サーバー：任意。** サーバーに入っていなくても、共有リストと OP 用コマンド以外はすべて使えます。サーバーにも同じ jar を入れると、それらが使えるようになります。
- この mod を入れていないプレイヤーも、mod 入りのサーバーに参加できます（`requireMod` をオンにしたサーバーを除く）。mod を入れたプレイヤーが mod なしのサーバーに参加するのも問題ありません。
- サーバーの設定：ゲーム内の `/invtodo opconfig`、または `config/inventorytodo/server.json`（12 項目、[wiki](https://junjun-lab.vercel.app/inventory-todo/ja/reference/server-config) を参照）。共有リストとゲーム内の設定はワールド内（`<world>/data/inventorytodo/`）に保存されます。

## 対応バージョン

<!-- support-table:start -->
| Minecraft | ローダー |
| --- | --- |
| 26.3 | Forge, NeoForge, Fabric |
| 26.2 | Forge, NeoForge, Fabric |
| 26.1.2 | Forge, NeoForge, Fabric |
| 26.1.1 | NeoForge, Fabric |
| 26.1 | NeoForge, Fabric |
| 1.21.11 | Forge, NeoForge, Fabric |
| 1.21.10 | Forge, NeoForge, Fabric |
| 1.21.9 | Forge, Fabric |
| 1.21.8 | Forge, NeoForge, Fabric |
| 1.21.7 | Fabric |
| 1.21.6 | Fabric |
| 1.21.5 | Forge, NeoForge, Fabric |
| 1.21.4 | Forge, NeoForge, Fabric |
| 1.21.3 | Forge, NeoForge, Fabric |
| 1.21.2 | Fabric |
| 1.21.1 | Forge, NeoForge, Fabric |
| 1.21 | NeoForge, Fabric |
| 1.20.6 | Forge, NeoForge, Fabric |
| 1.20.5 | Fabric |
| 1.20.4 | Forge, NeoForge, Fabric |
| 1.20.3 | Forge, Fabric |
| 1.20.2 | Forge, Fabric |
| 1.20.1 | Forge, NeoForge, Fabric |
| 1.20 | Forge, NeoForge, Fabric |
| 1.19.4 | Forge, Fabric |
| 1.19.3 | Forge, Fabric |
| 1.19.2 | Forge, Fabric |
| 1.19.1 | Forge, Fabric |
| 1.19 | Forge, Fabric |
| 1.18.2 | Forge, Fabric |
| 1.18.1 | Forge, Fabric |
| 1.18 | Forge, Fabric |
| 1.17.1 | Forge, Fabric |
| 1.17 | Fabric |
| 1.16.5 | Forge, Fabric |
| 1.16.4 | Forge, Fabric |
| 1.16.3 | Forge, Fabric |
| 1.16.2 | Fabric |
| 1.16.1 | Fabric |
| 1.16 | Fabric |
| 1.15.2 | Forge, Fabric |
| 1.15.1 | Forge, Fabric |
| 1.15 | Fabric |
| 1.14.4 | Forge, Fabric |
| 1.14.3 | Fabric |
| 1.14.2 | Fabric |
| 1.14.1 | Fabric |
| 1.14 | Fabric |
| 1.12.2 | Forge |
| 1.12.1 | Forge |
| 1.12 | Forge |
| 1.11.2 | Forge |
| 1.11 | Forge |
| 1.10.2 | Forge |
| 1.10 | Forge |
| 1.9.4 | Forge |
| 1.9 | Forge |
| 1.8.9 | Forge |
| 1.7.10 | Forge |
<!-- support-table:end -->

## 任意の連携

| mod | できること |
| --- | --- |
| NEI（元祖版・GTNH 版） | アイテム一覧からの修飾キー+クリック／ドラッグ＆ドロップ、アイコンクリックでレシピ・用途、リスト上で NEI のキー（R / U） |
| JEI（1.18 以降）/ EMI / REI（1.17 以降） | マウス下のアイテムを追加、ドラッグ＆ドロップ、アイコンクリックでレシピ・用途 |

## よくある質問

- **サーバーに必要？** 任意です。共有リストと OP 用コマンドを使うときだけ必要で、行を送る機能などはサーバーになくても使えます。
- **modpack に入れていい？** MIT ライセンスなので、許可なく自由に同梱できます。
- **リストはどこに保存される？** ゲームフォルダの `config/inventorytodo/`（ワールド・サーバーごとのファイルと、共通リスト）。共有リストはサーバー側のワールドフォルダに保存されます。
- **「GTNH ToDo」を使っていた** 初回起動時にリストと設定を自動で引き継ぎます。

## 開発者向け

ビルド方法とリリース手順は [README.md](README.md#for-developers) を参照してください（タグ `1.2.3` を push すると、GitHub Releases・Modrinth・CurseForge へ自動で公開されます）。

## ライセンス

[MIT](LICENSE)
