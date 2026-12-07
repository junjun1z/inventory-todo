---
description: Inventory ToDo のすべての設定項目と初期値・選択肢、settings.json と 1.7.10 の設定ファイルのキー、キー割り当て。
---

# 設定とキー割り当て

## 設定ページ

パネルのヘッダーの **`≡`** を押すと、パネルが設定ページに切り替わります。値を **クリック** すると変わり、**右クリック** で逆順に戻ります。**閉じる**（またはもう一度 `≡`）でリストに戻ります。変更はすぐに保存されます。

![パネルの中の設定ページ](/images/settings.webp)

| 設定 | 初期値 | 選択肢 | 働き |
|---|---|---|---|
| プレイ中に HUD を表示 | オン | オン / オフ | インベントリを閉じている間、未完了の行を画面に表示します。→ [HUD](/ja/guide/hud) |
| HUD の位置 | 右下 | 右下、右（中央）、右上、左上、左下、自由（ドラッグ） | HUD を表示する位置。HUD をドラッグすると「自由」になります |
| HUD で完了行を隠す | オン | オン / オフ | 完了した行を HUD に出しません |
| HUD の行数 | 6 | 3、4、5、6、8、10、15 | HUD に出す行数。残りは「ほか N 件」と表示 |
| HUD の表示内容 | 表示中のリスト | 表示中のリスト、ピン留めしたリスト | HUD に出すもの <Badge type="tip" text="1.4.0+" /> |
| ピン留めするリスト... | なし | | HUD に縦に並べるリストと、リストごとの行数・完了を隠す（[HUD](/ja/guide/hud#リストをピン留めする)） |
| HUD の背景 | 半透明のグレー | 半透明のグレー、なし | HUD の後ろの箱。なしにすると影付きの文字だけになります <Badge type="tip" text="1.4.1+" /> |
| 開いているコンテナの中も数える | オン | オン / オフ | 開いているチェスト・樽・機械などの中身もカウントに足します |
| リストの範囲 | ワールドごと | ワールドごと、全ワールド共通 | ワールド・サーバーごとに別のリストにするか、全部で 1 つにするか |
| アイテム追加の修飾キー | Alt | Alt、Ctrl、Shift | [修飾キー+クリックでの追加](/ja/guide/adding-items#インベントリで-alt-クリック) に使うキー |
| 一度に表示する行数 | 10 | 5、8、10、12、15、20 | パネルの高さ（行数）。長いリストはスクロール |
| パネルの幅 | 160 | 120、140、160、200、240、320 | パネルの幅（GUI のピクセル） |
| 数えるときに NBT を無視 | オン | オン / オフ | 目標のアイテムに NBT がないとき、NBT 付きのアイテムも数えます。→ [NBT とメタ値](/ja/guide/goals#nbt-とメタ値) |
| 共有リストの行が達成されたらチャットで知らせる | オフ | オン / オフ | [共有リスト](/ja/guide/sharing#共有リスト) の行が達成されたときにチャットに 1 行出します <Badge type="tip" text="1.3.0+" /> |
| ブロック中のプレイヤー | （なし） | | ブロック中の人数を表示。クリックで一覧が開き、名前をクリックするとブロック解除 <Badge type="tip" text="1.3.0+" /> |

::: tip リストの範囲
「ワールドごと」と「全ワールド共通」を切り替えても、リストが混ざったり消えたりはしません。それぞれ別のリストを持っていて、元に戻すと前のリストがまた表示されます。
:::

## settings.json

Minecraft 1.8.9 以降では、設定は `config/inventorytodo/settings.json` に保存されます。上の設定のほか、パネルの状態も入っています。普通は編集する必要はありません。編集する場合はゲームを終了してから行ってください。

| キー | 初期値 | 意味 |
|---|---|---|
| `addModifier` | `"ALT"` | `ALT`、`CTRL`、`SHIFT` |
| `maxVisibleRows` | `10` | 3〜40 |
| `panelWidth` | `160` | 120〜320 |
| `ignoreDataWhenTargetHasNone` | `true` | 数えるときに NBT を無視 |
| `countOpenContainer` | `true` | 開いているコンテナの中も数える |
| `scope` | `"WORLD"` | `WORLD` または `GLOBAL` |
| `hudEnabled` | `true` | プレイ中に HUD を表示 |
| `hudPos` | `"BOTTOM_RIGHT"` | `BOTTOM_RIGHT`、`RIGHT_CENTER`、`TOP_RIGHT`、`TOP_LEFT`、`BOTTOM_LEFT`、`FREE` |
| `hudFreeX`、`hudFreeY` | `1.0`、`0.75` | 自由配置の HUD の位置。HUD の左／上に空いている幅に対する割合（0〜1） |
| `hudMaxRows` | `6` | 1〜20 |
| `hudHideDone` | `true` | HUD で完了行を隠す |
| `hudSource` | `"CURRENT"` | `CURRENT` または `PINNED` |
| `hudBackground` | `"GRAY"` | `GRAY` または `NONE` <Badge type="tip" text="1.4.1+" /> |
| `hudPins` | `[]` | ピン留めしたリスト：`id`（`personal` かリストの ID）、`name`、`maxRows`、`hideDone` |
| `chatOnSharedDone` | `false` | 共有リストの行が達成されたらチャットで知らせる |
| `blocked` | `[]` | ブロック中のプレイヤー名 |
| `mode` | `"FOLLOW"` | パネルの配置：`FOLLOW`、`LEFT`、`FREE` |
| `freeX`、`freeY` | `4`、`30` | 自由配置のときのパネルの位置 |
| `minimized` | `false` | パネルを最小化しているか |

## Minecraft 1.7.10

1.7.10 では、設定は Forge の設定ファイル `config/inventorytodo/inventorytodo.cfg` にあり、ゲーム内の **Mods → Inventory ToDo → Config** で編集できます。パネルに `≡` ボタンはありません。

| キー | 初期値 | 意味 |
|---|---|---|
| `addModifier` | `ALT` | `ALT`、`CTRL`、`SHIFT` |
| `maxVisibleRows` | `10` | 3〜40 |
| `panelWidth` | `160` | 120〜320 |
| `ignoreNbtWhenTargetHasNone` | `true` | 数えるときに NBT を無視 |
| `hudEnabled` | `true` | プレイ中に HUD を表示 |
| `hudAnchor` | `BOTTOM_RIGHT` | `TOP_LEFT`、`TOP_RIGHT`、`BOTTOM_LEFT`、`BOTTOM_RIGHT`、`FREE` |
| `hudFreeX`、`hudFreeY` | `1.0`、`0.75` | 自由配置の HUD の位置（0 = 左端／上端、1 = 右端／下端） |
| `hudOffsetX`、`hudOffsetY` | `4`、`4` | HUD と画面の端の距離 |
| `hudMaxRows` | `6` | 1〜30 |
| `hudSource` | `CURRENT` | `CURRENT` または `PINNED`（⇄ メニューでも変更可） |
| `hudBackground` | `GRAY` | `GRAY` または `NONE` <Badge type="tip" text="1.4.1+" /> |
| `hudPins` | （空） | ピン留めしたリスト。⇄ メニュー → ピン留めするリスト... で設定 |
| `countOpenContainer` | `true` | 開いているコンテナの中も数える |
| `listScope` | `WORLD` | `WORLD` または `GLOBAL` |
| `chatOnSharedDone` | `false` | 共有リストの行が達成されたらチャットで知らせる |
| `blockedPlayers` | （空） | ブロック中のプレイヤー名 |

## キー割り当て

どちらも初期状態では未割り当てです。**設定 → 操作設定 → キー割り当て** の *Inventory ToDo* で設定します。

| キー割り当て | 働き |
|---|---|
| ToDo の HUD 表示を切り替え | [HUD](/ja/guide/hud) のオン／オフ |
| マウス下のアイテムを ToDo に追加 | マウスの下のアイテム（インベントリやレシピビューアーの一覧）を追加 |

パネルの中の操作：

| キー | 場所 | |
|---|---|---|
| Enter / Esc | メモ・目標数・名前の入力中 | 確定 / 取り消し |
| Esc | 選択モード | 選択モードを終わる |
| Shift+ホイール | 行の上 | 行を上下に移動 |
| ホイール（+ Shift / Ctrl） | カウンターの上 | 目標数を 1（16 / 64）ずつ変更 |
| Ctrl+クリック | アイテムのアイコン | [レシピの材料](/ja/guide/recipe-ingredients) を追加 |
