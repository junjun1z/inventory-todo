---
description: Inventory ToDo のチャットコマンド。/invtodo（別名 /itodo）のプレイヤー用コマンドと、サーバー管理者・マップ制作者向けの OP／コマンドブロック用コマンド。
---

# コマンド

Inventory ToDo のコマンドは **`/invtodo`** 1 つで、短い別名 **`/itodo`** も使えます。3 つのグループがあります：

- [プレイヤー用コマンド](#プレイヤー用コマンド)：表示中のリストを編集。クライアント側で動き、OP は不要、どのサーバーでも使えます。
- [共有コマンド](#共有コマンド)：共有リスト、リストの切り替え、プレイヤーのブロック。
- [OP コマンド](#op-コマンド)：ほかのプレイヤーのリストやサーバー設定を変更。OP とコマンドブロック用で、サーバーに mod が必要です。

Tab 補完は Forge 1.14–1.17.1 と Fabric 1.14–1.16.1 以外のすべてのバージョンで使えます（これらのバージョンでもコマンド自体は動きます）。

## プレイヤー用コマンド

パネルに表示中のリスト（個人リスト、または切り替えた共有リスト）が対象です。

| コマンド | 働き |
|---|---|
| `/invtodo add item <ID> [数]` | アイテム行を追加。`数` は目標数（省略時 1） |
| `/invtodo add text "<文字>"` | テキスト行を追加 |
| `/invtodo add chest` | 見ているコンテナの中身を追加（下記） |
| `/invtodo remove item <ID> [数]` | 一致するアイテム行を削除（`数` = 最大何行か。下から） |
| `/invtodo remove text "<文字>" [数]` | 一致するテキスト行を削除 |
| `/invtodo remove chest` | そのコンテナで `add chest` が追加する行をちょうど削除 |
| `/invtodo clear` | 全行を削除 |
| `/invtodo clear done` | 完了した行だけ削除 |

アイテム ID は、そのバージョンの `/give` と同じ書き方で、データも書けます：

```
/invtodo add item minecraft:iron_ingot 64
/invtodo add item minecraft:diamond_sword{Damage:0}        (1.13 – 1.20.4)
/invtodo add item minecraft:paper[custom_name="Map"]       (1.20.5 以降)
/invtodo add item minecraft:wool:14 16                     (1.7.10 – 1.12.2: ID:メタ)
```

`remove item minecraft:diamond_sword` のようにデータなしで書くとダイヤの剣の行をすべて、データ付きならデータが完全に一致する行だけを削除します。

**`add chest`**：同じアイテムは 1 行にまとめられ、合計が目標数になります。**名前を付けた紙** は、その名前のテキスト行になります。サーバーに mod があれば、見ているコンテナ（10 ブロック以内）をサーバーが読み取ります。ない場合は、先に一度そのコンテナを開いてください（中身を覚えておきます）。

サーバーが編集を禁止している（`playersCanEdit`）ときは、個人リストに対するこれらのコマンドは拒否されます。OP が追加した行は保護されています。→ [サーバー設定](/ja/reference/server-config)

## 共有コマンド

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

- `share` と `switch` はサーバーに mod が必要です。サーバーにないときはヘルプにも出ません。
- スペースを含む名前は引用符で囲みます：`/invtodo switch "Team Base"`。
- `invite`・`leave`・`kick`・`disband`・`owner` は、いま表示している共有リストが対象です。
- 行の送信やコピーのコマンドはありません。パネルから行ってください。

## OP コマンド

OP（権限レベル 2）、サーバーコンソール、**コマンドブロック** 用です。サーバーに Inventory ToDo が必要です。手順の例は [サーバー管理者・マップ制作者向け](/ja/guide/admins) を見てください。

| コマンド | 働き |
|---|---|
| `/invtodo opadd <対象> item <ID> [数] [once] [silent]` | アイテム行を追加（`数` = 目標数、省略時 1） |
| `/invtodo opadd <対象> text "<文字>" [once] [silent]` | テキスト行を追加 |
| `/invtodo opadd <対象> chest <x> <y> <z> [in <ディメンション>] [once] [silent]` | コンテナの中身を追加（`add chest` と同じくまとめる。名前付きの紙 = テキスト行） |
| `/invtodo opremove <対象> item\|text ... [数] [silent]` | 一致する行を削除 |
| `/invtodo opremove <対象> chest <x> <y> <z> [in <ディメンション>] [silent]` | 同じコンテナでの `opadd ... chest` のちょうど逆 |
| `/invtodo opclear <対象> [done] [silent]` | 全行、または完了した行だけを削除 |
| `/invtodo opdone <対象> item\|text ... [silent]` | 一致する行を完了にする（クエスト） |
| `/invtodo opundone <対象> item\|text ... [silent]` | 未完了に戻す |
| `/invtodo opview <対象>` | リストをチャットに表示 |
| `/invtodo opshare create <名前> [オーナー]` | 共有リストを作る。オーナーなしなら **サーバー管理** のリスト（メンバーは抜けたり招待したりできない） |
| `/invtodo opshare createfor <プレイヤー> [接頭辞]` | プレイヤーごとにサーバー管理のリストを 1 つ作る。名前は `<接頭辞><プレイヤー>`（既定の接頭辞は `ToDo-`） |
| `/invtodo opshare add <名前> <プレイヤー> [silent]` | 共有リストにプレイヤーを加える |
| `/invtodo opshare kick <名前> <プレイヤー>` | 共有リストからプレイヤーを外す |
| `/invtodo opshare owner <名前> <プレイヤー>` | オーナーを決める（サーバー管理のリストは普通のリストになる） |
| `/invtodo opshare disband <名前>` | 共有リストを削除 |
| `/invtodo opshare list` | サーバーの全共有リスト |
| `/invtodo opshare members <名前>` | リストのメンバー |
| `/invtodo opconfig` | パネルにサーバー設定画面を開く（1.7.10 はチャットにボタン付きで表示） |
| `/invtodo opconfig <設定> [値]` | 設定を 1 つ表示・変更。→ [サーバー設定](/ja/reference/server-config) |

### 対象

`<対象>` には次のどれかを書きます：

- プレイヤー名：`Steve`
- セレクター：`@a`、`@p`、`@a[team=red]`、`@r` など
- `shared <リスト名>`：共有リスト。例 `shared "Team Base"`

プレイヤーが対象のとき、そのプレイヤーに **`opshare createfor` で作ったリスト** があればそこへ、なければ個人リストへ入ります。プレイヤーはオンラインで mod を入れている必要があります。セレクターでは、残りのプレイヤーには実行され、飛ばしたプレイヤーが報告されます。

### オプション

| オプション | 意味 |
|---|---|
| `once` | 同じ行がすでにあれば何も追加しない。リピートのコマンドブロックや、同じ場所に何度も入るときに安全 |
| `silent` | プレイヤーにチャットで知らせない（実行者へのフィードバックは出る） |
| `in <ディメンション>` | 別のディメンションのコンテナ。例 `in minecraft:the_nether`。省略時は実行者のディメンション |
| `done`（opclear） | 完了した行だけ |

座標はバニラのコマンドと同じく実行者からの相対座標（`~ ~-1 ~`）も使えます。

### OP コマンドで追加した行

`opadd` で追加した行は **管理者の行** になり、鍵のマークが付きます。既定では、プレイヤーは削除・編集・チェックができません。アイテム行はアイテムを持つと、テキスト行は `opdone` を実行すると完了します。完了した管理者の行は削除できます。これらはすべて [サーバー設定](/ja/reference/server-config) で変えられます。

### コマンドブロック

OP コマンドはすべてコマンドブロックで使えます。**成功数** は変わった行の数（0 = 何も起きなかった）なので、コンパレーターは実際に追加・削除・チェックされたときだけ反応します。1.8–1.12.2 では `QueryResult` の統計でも取れます。

```
/invtodo opadd @p text "隠された図書館を探す" once
/invtodo opdone @a[distance=..30] text "ウィザーを倒す"
/invtodo opadd @p chest ~ ~-2 ~ once
```
