---
description: Inventory ToDo をクライアントに（必要ならサーバーにも）入れる方法。どのファイルを使うか、Fabric で必要なもの、リストの保存場所。
---

# インストール

## クライアント（必須）

1. [Modrinth](https://modrinth.com/mod/inventory-todo) か [CurseForge](https://www.curseforge.com/minecraft/mc-mods/inventory-todo) から、使っている Minecraft のバージョンとローダーに合うファイルをダウンロードします。全バージョンの一覧は [対応バージョン](/ja/reference/versions) にあります。
2. jar をゲームの `mods` フォルダーに入れます。
3. **Fabric** の場合は [Fabric API](https://modrinth.com/mod/fabric-api) も入れてください（多くの Fabric pack には最初から入っています）。Forge と NeoForge はほかに何も要りません。
4. ゲームを起動してインベントリを開くと、左側に ToDo パネルが出ます。

これで完了です。レシピビューアー（NEI / JEI / EMI / REI）は任意で、入っていれば自動で連携します。

::: tip NeoForge で Forge 版を使う
Minecraft 1.20 と 1.20.1 では、Forge 版の jar が NeoForge でも動きます（配布ページでも両方のローダーに登録されています）。それより新しいバージョンには NeoForge 専用の jar があります。
:::

## サーバー（任意）

サーバーに mod が **なくても**、[ほかのプレイヤーに行を送る](./sharing#プレイヤーに行を送る) ことやリストのコピーを含めて、すべての機能が使えます。サーバーに必要なのは [共有リスト](./sharing#共有リスト) を使うときだけです。

共有リストを使うには、**同じ jar** をサーバーの `mods` フォルダーに入れます（Fabric サーバーには Fabric API も必要です）。シングルプレイと LAN のワールドでは、内蔵サーバーが mod を動かすのでそのまま共有リストを使えます。

組み合わせは自由です：

| サーバー | クライアント | 使える機能 |
|---|---|---|
| mod なし | mod あり | 共有リスト以外のすべて |
| mod あり | mod あり | 共有リストを含むすべて |
| mod あり | mod なし | 普通に参加して遊べます（パネルは出ません）。サーバーが `requireMod` をオンにしているときを除く |

サーバーの設定はゲーム内の `/invtodo opconfig` か `config/inventorytodo/server.json` で変えられます。→ [サーバー設定](/ja/reference/server-config)、[サーバーの OP・マップ制作者向け](/ja/guide/admins)

## Modpack に入れる

Inventory ToDo は MIT ライセンスです。公開・非公開を問わず、許可なしでどの modpack にも入れられます。クライアント専用として配布して構いません。サーバーパックがある場合は、そこにも jar を入れると共有リストが使えるようになります。

## リストの保存場所

| 内容 | 場所 |
|---|---|
| リスト | `config/inventorytodo/lists/`（ワールド・サーバーごとに 1 ファイル。「全ワールド共通」は `global.json`） |
| 設定（1.8.9 以降） | `config/inventorytodo/settings.json` |
| 設定（1.7.10） | `config/inventorytodo/inventorytodo.cfg` |
| 共有リスト | サーバーの `<world>/data/inventorytodo/` |

mod を追加・削除してもリストは壊れません。mod がなくなったアイテムは `[不明なアイテム]` と表示されます。

::: info 「GTNH ToDo」を使っていた方へ
Inventory ToDo は GTNH ToDo の後継です。初回起動時にリストと設定が自動で引き継がれます。
:::

## 次に読む

- [パネル](./panel)：各ボタンの働き
- [アイテムの追加](./adding-items)
