---
description: Inventory ToDo のチャットコマンド。/invtodo（別名 /itodo）で共有リスト、リストの切り替え、プレイヤーのブロック。
---

# コマンド

Inventory ToDo のコマンドはクライアント側の **`/invtodo`** 1 つで、短い別名 **`/itodo`** も使えます。どの操作もマウスでできます。→ [共有](/ja/guide/sharing)

| コマンド | 働き |
|---|---|
| `/invtodo help` | コマンドの一覧（`/invtodo` だけでも同じ） |
| `/invtodo share create <名前>` | 個人リスト全体から共有リストを作る |
| `/invtodo share invite <プレイヤー>` | 表示中の共有リストにプレイヤーを招待 |
| `/invtodo share accept` | 最新の招待を受ける |
| `/invtodo share decline` | 最新の招待を断る |
| `/invtodo share leave` | 表示中の共有リストから抜ける |
| `/invtodo share kick <プレイヤー>` | メンバーを外す（オーナーのみ） |
| `/invtodo share disband` | 表示中の共有リストを全員分削除（オーナーのみ） |
| `/invtodo share owner <プレイヤー>` | ほかのメンバーをオーナーにする（オーナーのみ） |
| `/invtodo share list` | 参加している共有リストとメンバー（`*` = オーナー、緑 = オンライン） |
| `/invtodo switch <名前>` | パネルと HUD に表示するリストを切り替え。`personal` で個人リスト |
| `/invtodo block <プレイヤー>` | プレイヤーからのリストと招待を無視 |
| `/invtodo unblock <プレイヤー>` | ブロックを解除 |

補足：

- `share` と `switch` はサーバーに mod が必要です。サーバーにないときはヘルプにも出ません。
- スペースを含む名前は引用符で囲みます：`/invtodo switch "Team Base"`。
- `invite`・`leave`・`kick`・`disband`・`owner` は、いま表示している共有リストが対象です。先に `/invtodo switch <名前>` で切り替えてください。
- クライアント側のコマンドなので、mod を入れているプレイヤーなら誰でも使えます。OP 権限は要りません。
- Forge 1.14〜1.17.1 と Fabric 1.14〜1.16.1 では、コマンドは使えますが Tab 補完はありません。

行を送る・コピーする・取り込むコマンドはありません。パネルから操作してください。
