---
description: Inventory ToDo が対応している Minecraft のバージョンとローダー（Forge・Fabric・NeoForge、1.7.10〜26.3）と、任意のレシピビューアー連携。
---

# 対応バージョン

Inventory ToDo は **1.7.10 から 26.3** までのすべての Minecraft リリースに対応しています。そのバージョンにローダーがあれば Forge・Fabric・NeoForge のどれでも使えます。使っているバージョンとローダーに合うファイルを [Modrinth](https://modrinth.com/mod/inventory-todo) か [CurseForge](https://www.curseforge.com/minecraft/mc-mods/inventory-todo) からダウンロードしてください。

- **前提 mod は不要です。** Fabric 版は多くの Fabric mod と同じく [Fabric API](https://modrinth.com/mod/fabric-api) を使います。
- クライアントとサーバーで同じ jar を使います。サーバーへの導入は [任意](/ja/guide/getting-started#サーバー-任意) です。
- 1.20 と 1.20.1 では Forge 版の jar が NeoForge でも動きます。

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

## 任意の連携

どれも必須ではありません。入っていれば自動で連携します。

| mod | できること |
|---|---|
| NEI（オリジナルまたは GTNH 版） | 一覧から修飾キー+クリック・ドラッグ＆ドロップで追加、アイコンのクリックでレシピ／用途、一覧のアイテム上で NEI のキー（R / U） |
| JEI（1.18 以降） | マウス下のアイテムの追加、ドラッグ＆ドロップ、アイコンのクリックでレシピ／用途 |
| EMI | マウス下のアイテムの追加、ドラッグ＆ドロップ、アイコンのクリックでレシピ／用途 |
| REI（1.17 以降） | マウス下のアイテムの追加、ドラッグ＆ドロップ、アイコンのクリックでレシピ／用途 |

→ [アイテムの追加](/ja/guide/adding-items#レシピビューアーから)

## バージョンによる違い

- **1.7.10：** 設定はパネルの設定ページではなく *Mods → Inventory ToDo → Config* にあります。「HUD で完了行を隠す」の設定はありません。→ [設定](/ja/reference/settings#minecraft-1-7-10)
- **Forge 1.14〜1.17.1 と Fabric 1.14〜1.16.1：** `/invtodo` コマンドは使えますが Tab 補完はありません。
- **1.12.2 以前：** アイテム ID にメタ値があるので、検索で `modid:name:meta` が使えます。
