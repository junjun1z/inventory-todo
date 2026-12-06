---
description: Inventory ToDo のサーバー設定。ゲーム内の /invtodo opconfig か config/inventorytodo/server.json で変更。ワールドごとの値は <world>/data/inventorytodo/settings.json。
---

# サーバー設定

サーバーへの導入は任意です。導入すると、[共有リスト](/ja/guide/sharing#共有リスト)、[OP コマンド](/ja/reference/commands#op-コマンド)、そして下の設定が使えるようになります。

## 設定の変え方

**ゲーム内（OP）：** `/invtodo opconfig` を実行するか、パネルの設定の一番下にある「サーバー設定（OP）…」をクリックすると、サーバー設定画面が開きます。

- 四角をクリックすると ON / OFF が切り替わります。
- 数値や名前の欄はクリックして入力し、Enter で決定します。タブ名を空にすると各言語の既定の名前になります。
- 名前にマウスを乗せると説明と初期値が出ます。↺ ボタンで初期値に戻ります。

変更は全員にすぐ反映されます。再起動は要りません。保存先はワールドの `<world>/data/inventorytodo/settings.json` です（下の「ファイルで」を参照）。「完了」か Esc で閉じます。OP でないプレイヤーは変更できません（サーバーが確認します）。

![サーバー設定画面](/images/ja/ops-settings.webp)

**コマンドで**（OP、コンソール、コマンドブロック）：

```
/invtodo opconfig                          全設定を表示（mod を入れたプレイヤーには設定画面）
/invtodo opconfig playersCanEdit           設定を 1 つ表示
/invtodo opconfig playersCanEdit false     変更
/invtodo opconfig tabNameServer "クエスト"  文字の設定：スペースを含むときは引用符、"" で既定の名前
/invtodo opconfig playersCanEdit default   どの設定も既定値に戻す
```

**ファイルで：**

| ファイル | 意味 |
|---|---|
| `config/inventorytodo/server.json` | このサーバーの全ワールドの既定値。サーバーを止めてから編集 |
| `<world>/data/inventorytodo/settings.json` | `opconfig` で変えた値。`server.json` より優先され、ワールドと一緒に移動するので、**配布マップ** は設定ごと配れます |

ワールドのファイルに書かれるのはゲーム内で変えた設定だけで、それ以外は `server.json` の値が使われます。

::: warning どちらのファイルが優先されるか
`/invtodo opconfig`（コマンドも設定画面も）は **必ず `<world>/data/inventorytodo/settings.json` に書き込み**、`server.json` には書きません。ワールドのファイルにある設定は、`config/inventorytodo/server.json` の同じ設定より **優先** されます。そのため、ゲーム内で変えた設定は、あとで `server.json` を編集しても変わりません。`opconfig <設定> default` も、mod の既定値をワールドのファイルに書き込みます。`server.json` の値に戻したいときは、サーバーを止めて、ワールドフォルダーの `settings.json` からその設定（またはファイルごと）を消してください。
:::

## 設定の一覧

| 設定 | 既定値 | 働き |
|---|---|---|
| `requireMod` | `false` | Inventory ToDo を入れていないプレイヤーを、参加 15 秒後に「mod が必要」というメッセージ付きでキック |
| `playersCanEdit` | `true` | `false`：個人リストが読み取り専用になる。追加・削除・編集・並べ替え・インポートができない（テキスト行のチェックはできる）。リストをクエストログにするマップ向け |
| `playersCanDeleteOpRows` | `false` | OP コマンドで追加された行をプレイヤーが削除できる |
| `playersCanEditOpRows` | `false` | OP コマンドで追加された行の文字と目標数をプレイヤーが変えられる |
| `opRowsManualDone` | `false` | OP コマンドで追加された行をプレイヤーが手でチェックできる。オフなら OP のアイテム行はアイテムを持ったときだけ、テキスト行は `/invtodo opdone` だけで完了 |
| `deleteDoneOpRows` | `true` | 完了した OP の行はいつでも削除できる（上の設定で禁止していても） |
| `autoRemoveDoneOpRows` | `false` | 完了した OP の行が自動で消える |
| `allowSendRows` | `true` | プレイヤー同士でチャットを使って行を送れる |
| `personalList` | `true` | `false`：個人リストを使えない。「自分」タブが消え、個人リストへのプレイヤーのコマンドとインポートは拒否、プレイヤーを対象にした OP コマンドはエラー、HUD にも出ない。行は消えず、オンに戻すと元どおり。サーバーのリストだけを使うマップ向け |
| `sharedLists` | `true` | プレイヤーが共有リストを作れる（「共有」タブ）。OP が作るサーバーのリストは常に使える |
| `maxListsPerPlayer` | `10` | 1 人が入れる共有リストの数（1–1000）。OP コマンドは無視 |
| `maxRowsPerList` | `200` | 1 つの共有リストの最大行数（1–10000）。OP コマンドは無視 |
| `maxChestRows` | `30` | 1 つのコンテナから読める最大行数（まとめた後、1–1000）。超えると何も追加されない |
| `hudForceServerList` | `false` | 各プレイヤーのサーバーのリスト（「サーバー」タブで最後に選んだもの。`opswitch` でも変わる）を、本人の設定に関係なく HUD の一番上に常に表示。クエストマップ向け |
| `tabNameMine` | 空 | 「自分」タブの名前。空 = 各言語の既定の名前。文字（最大 12 文字）を入れると全員にそのまま表示 |
| `tabNameShared` | 空 | 「共有」タブの名前（同上） |
| `tabNameServer` | 空 | 「サーバー」タブの名前。例 `クエスト`（HUD の見出しにも使われる） |

使えるタブが 1 つもない（個人リストと共有リストがオフで、サーバーのリストにも入っていない）ときは、パネルに「このサーバーで使えるリストはありません」と出ます。

1.3 の `server.json` の `"enabled"`（共有リスト）もそのまま読まれ、`sharedLists` と同じ意味になります。

## OP の行

`/invtodo opadd` で追加した行は **OP の行** です。パネルで小さな鍵が付き、上の `...OpRows` の設定に従います。既定値なら、渡したクエストをプレイヤーが消すことはできず、完了したら片付けられます。プレイヤーが自分で追加した行は、これらの設定の影響を受けません（`playersCanEdit` を除く）。

## データの保存場所

共有リストとワールドの設定はワールドの中 `<world>/data/inventorytodo/` に保存されます。ワールドフォルダと一緒に移動し、ワールドのバックアップにも含まれます。シングルプレイと LAN では、内部サーバーがセーブデータ内の同じフォルダを使います。

## サーバーに要らないもの

- 行の送信とリストのコピーは、サーバーに mod がなくても使えます。
- mod を入れていないプレイヤーも、mod のあるサーバーに参加できます（`requireMod` をオンにしない限り）。
- 権限プラグインは不要です。OP コマンドは通常の OP レベル 2 を使い、プレイヤー用コマンドは各プレイヤーのクライアントで動きます。
