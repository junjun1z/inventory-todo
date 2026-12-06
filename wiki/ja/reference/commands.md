---
description: Inventory ToDo のチャットコマンド。/invtodo（別名 /itodo）のプレイヤー用コマンドと、サーバーの OP・マップ制作者向けの OP／コマンドブロック用コマンド。
---

# コマンド

Inventory ToDo のコマンドは **`/invtodo`** 1 つで、短い別名 **`/itodo`** も使えます。3 つのグループがあります：

- [プレイヤー用コマンド](#プレイヤー用コマンド)：表示中のリストを編集。クライアント側で動き、OP は不要、どのサーバーでも使えます。
- [共有コマンド](#共有コマンド)：共有リスト、リストの切り替え、プレイヤーのブロック。
- [OP コマンド](#op-コマンド)：ほかのプレイヤーのリストやサーバー設定を変更。OP とコマンドブロック用で、サーバーに mod が必要です。

Tab 補完は Forge 1.14–1.17.1 と Fabric 1.14–1.16.1 以外のすべてのバージョンで使えます（これらのバージョンでもコマンド自体は動きます）。

## チャットのヘルプ <Badge type="tip" text="1.4.0+" />

`/invtodo help`（`/invtodo` だけでも同じ）は、コマンドをグループに分けて表示します：**自分のリスト**、**リストの切り替え**、**共有リスト**、**その他**、OP にはさらに **OP: 行**、**OP: リストの管理**、**OP: 設定**。1 コマンド 1 行で、マウスを乗せると詳しい使い方、クリックするとチャット欄にコマンドが入ります。

OP は全部だと長いので、`/invtodo help <グループ>` で 1 つのグループだけ表示できます：

| グループ | コマンド |
|---|---|
| `list` | `add`, `remove`, `clear`, `show` |
| `switch` | `switch` |
| `sharelist` | `sharelist ...` |
| `other` | `block`, `unblock`, `help` |
| `op`（OP） | OP の 3 グループすべて |
| `oprows`（OP） | `opadd`, `opremove`, `opclear`, `opdone`, `opundone`, `opcheck`, `opview` |
| `oplist`（OP） | `oplist ...`, `opswitch` |
| `opconfig`（OP） | `opconfig` |

使えないグループは表示されません（たとえば mod のないサーバーでの `switch` と `sharelist`、OP でないプレイヤーには OP のグループ）。最後の行にはグループ名が並び、クリックすると `/invtodo help ` が入力されます。サーバーコンソールやコマンドブロックの `/invtodo help` は、OP のグループを使い方の全行つきで表示します。

![/invtodo help oprows で opadd の行にマウスを乗せたところ：opadd の使い方と対象の書き方](/images/ja/ops-help.webp)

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
| `/invtodo show` | 表示中のリストをチャットに出す（サーバーに mod がなくても使える） |

アイテム ID は、そのバージョンの `/give` と同じ書き方で、データも書けます：

```
/invtodo add item minecraft:iron_ingot 64
/invtodo add item minecraft:diamond_sword{Damage:0}        (1.13 – 1.20.4)
/invtodo add item minecraft:paper[custom_name="Map"]       (1.20.5 以降)
/invtodo add item minecraft:wool:14 16                     (1.7.10 – 1.12.2: ID:メタ)
```

`remove item minecraft:diamond_sword` のようにデータなしで書くとダイヤの剣の行をすべて、データ付きならデータが完全に一致する行だけを削除します。

**`add chest`**：同じアイテムは 1 行にまとめられ、合計が目標数になります。**名前を付けた紙** は、その名前のテキスト行になります。サーバーに mod があれば、見ているコンテナ（10 ブロック以内）をサーバーが読み取ります。ない場合は、先に一度そのコンテナを開いてください（中身を覚えておきます）。

サーバーが編集（`playersCanEdit`）や個人リスト（`personalList`）を無効にしているときは、個人リストに対するこれらのコマンドは拒否されます。OP が追加した行は保護されています。→ [サーバー設定](/ja/reference/server-config)

## 共有コマンド

| コマンド | 働き |
|---|---|
| `/invtodo help [<グループ>]` | コマンドの一覧をグループごとに表示（`/invtodo` だけでも同じ）。→ [チャットのヘルプ](#チャットのヘルプ) |
| `/invtodo sharelist create <名前>` | 個人リスト全体から共有リストを作る |
| `/invtodo sharelist invite <プレイヤー>` | 表示中の共有リストにプレイヤーを招待 |
| `/invtodo sharelist accept` | 最新の招待を受ける |
| `/invtodo sharelist decline` | 最新の招待を断る |
| `/invtodo sharelist leave` | 表示中の共有リストから抜ける |
| `/invtodo sharelist kick <プレイヤー>` | メンバーを外す（オーナーのみ） |
| `/invtodo sharelist disband` | 表示中の共有リストを全員分削除（オーナーのみ） |
| `/invtodo sharelist owner <プレイヤー>` | ほかのメンバーをオーナーにする（オーナーのみ） |
| `/invtodo sharelist list` | 参加している共有リストとメンバー（`*` = オーナー、緑 = オンライン） |
| `/invtodo switch personal` | パネルと HUD に個人リストを表示 |
| `/invtodo switch sharelist <名前>` | 参加している共有リストを表示 |
| `/invtodo switch oplist <名前>` | 参加しているサーバーのリストを表示 |
| `/invtodo switch oplistfor <接頭辞>` | その接頭辞で作られた自分用のサーバーのリスト（`oplist createfor`）を表示 |
| `/invtodo switch <名前>` | 名前でリストを表示 |
| `/invtodo block <プレイヤー>` | プレイヤーからのリストと招待を無視 |
| `/invtodo unblock <プレイヤー>` | ブロックを解除 |

- `sharelist` と `switch` はサーバーに mod が必要です。サーバーにないときはヘルプにも出ません。（1.3 の `share` も `sharelist` の隠し別名として使えます）
- スペースを含む名前は引用符で囲みます：`/invtodo switch "Team Base"`。
- `invite`・`leave`・`kick`・`disband`・`owner` は、いま表示している共有リストが対象です。
- 行の送信やコピーのコマンドはありません。パネルから行ってください。

## OP コマンド

OP（権限レベル 2）、サーバーコンソール、**コマンドブロック** 用です。サーバーに Inventory ToDo が必要です。手順の例は [サーバーの OP・マップ制作者向け](/ja/guide/admins) を見てください。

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
| `/invtodo opcheck <対象> item <ID> [数] [done]` | 一致するアイテム行を数える（何も変えない。→ [進み具合を調べる](#進み具合を調べる)） |
| `/invtodo opcheck <対象> text "<文字>" [done]` | 一致するテキスト行を数える |
| `/invtodo opswitch <プレイヤー> personal\|sharelist <名前>\|oplist <名前>\|oplistfor <接頭辞> [silent]` | プレイヤーのパネルと HUD に表示するリストを切り替える（メンバーであること） |
| `/invtodo oplist create <名前>` | **サーバーのリスト** を作る（所有者なし。メンバーは抜けたり招待したりできない） |
| `/invtodo oplist createfor <プレイヤー> <接頭辞>` | プレイヤーごとにサーバーのリストを 1 つ作る。名前は `<接頭辞><プレイヤー>`。接頭辞は必須 |
| `/invtodo oplist add <名前> <プレイヤー> [silent]` | サーバーのリストや共有リストにプレイヤーを加える（招待不要） |
| `/invtodo oplist kick <名前> <プレイヤー>` | リストからプレイヤーを外す |
| `/invtodo oplist rename <名前> <新しい名前>` | リストの名前を変える |
| `/invtodo oplist disband <名前>` | リストを削除 |
| `/invtodo oplist list` | サーバーの全共有リストとサーバーのリスト |
| `/invtodo oplist members <名前>` | リストのメンバー |
| `/invtodo opconfig` | サーバー設定画面を開く |
| `/invtodo opconfig <設定> [値]` | 設定を 1 つ表示・変更。→ [サーバー設定](/ja/reference/server-config) |

### リストの種類

リストは 3 種類あります：

| 種類 | 作る人 | 所有者 | パネルのタブ |
|---|---|---|---|
| **個人リスト** | 全員が 1 つ持つ | 本人 | 自分 |
| **共有リスト**（`sharelist`） | プレイヤーがフレンドと共有 | 作ったプレイヤー | 共有 |
| **サーバーのリスト**（`oplist`） | OP（`oplist create`・`oplist createfor`） | なし（OP が管理） | サーバー |

`oplist` のコマンドはプレイヤーの共有リストにも使えます（追加・外す・名前変更・削除・メンバー表示）。OP が整理するときに使えます。

### 対象

`<対象>` には次のどれかを書きます：

| 対象 | 行が入る先 |
|---|---|
| `Steve`、`@a`、`@p`、`@a[team=red]` など | 各プレイヤーの **個人リスト** |
| `sharelist <名前>` | プレイヤーが作った共有リスト |
| `oplist <名前>` | サーバーのリスト |
| `oplistfor <接頭辞> <プレイヤー>` | `oplist createfor <プレイヤー> <接頭辞>` で作った、各プレイヤー用のサーバーのリスト |

例：`opadd @a text "ようこそ"`、`opadd oplist "メインクエスト" item minecraft:diamond 3`、`opdone oplistfor Quest- @p text "案内人と話す"`。

個人リストが対象のとき、プレイヤーはオンラインで mod を入れている必要があります。セレクターでは、残りのプレイヤーには実行され、飛ばしたプレイヤー（オフライン、mod なし、その接頭辞のリストがない）が報告されます。種類を間違えた（サーバーのリストに `sharelist` を使ったなど）ときは、分かりやすいエラーになります。

### オプション

| オプション | 意味 |
|---|---|
| `once` | 同じ行がすでにあれば何も追加しない。リピートのコマンドブロックや、同じ場所に何度も入るときに安全 |
| `silent` | プレイヤーにチャットで知らせない（実行者へのフィードバックは出る） |
| `in <ディメンション>` | 別のディメンションのコンテナ。例 `in minecraft:the_nether`。省略時は実行者のディメンション |
| `done`（opclear・opcheck） | 完了した行だけ |

座標はバニラのコマンドと同じく実行者からの相対座標（`~ ~-1 ~`）も使えます。

### OP コマンドで追加した行

`opadd` で追加した行は **OP の行** になり、鍵のマークが付きます。既定では、プレイヤーは削除・編集・チェックができません。アイテム行はアイテムを持つと、テキスト行は `opdone` を実行すると完了します。完了した OP の行は削除できます。これらはすべて [サーバー設定](/ja/reference/server-config) で変えられます。

### 進み具合を調べる

`opcheck` は何も変えず、数えるだけです。リストが **1 つ**（プレイヤー名、`@p`、`oplist <名前>` など）なら、結果は一致した行の数です。セレクターで **複数** のプレイヤーが対象なら、結果は一致する行を持つプレイヤーの数なので、人数と比べられます。`数` はアイテム行の目標数と一致するもの、`done` は完了した行だけを数えます。

```
/invtodo opcheck @p text "隠された図書館を探す" done        -> そのプレイヤーが完了していれば 1
/invtodo opcheck oplistfor Quest- @a item minecraft:diamond 5 done   -> ダイヤ 5 個を集め終えたプレイヤーの数
```

### コマンドブロック

OP コマンドはすべてコマンドブロックで使えます。**結果** は変わった行の数で、何も変わらなかった（結果 0）コマンドは **失敗** になります。そのためコンパレーターは実際に追加・削除・チェックされたときだけ、`opcheck` では一致があるときだけ反応します。正確な数（`opcheck` では上で説明した数）は `/execute store result ...`（1.13 以降）で保存でき、1.8–1.12.2 では `QueryResult` の統計で取れます。

```
/invtodo opadd @p text "隠された図書館を探す" once
/invtodo opdone @a[distance=..30] text "ウィザーを倒す"
/invtodo opadd @p chest ~ ~-2 ~ once
```
