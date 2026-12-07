---
layout: home
title: Inventory ToDo Wiki
description: Inventory ToDo は、インベントリの横に ToDo リストを出せる Minecraft mod です。メモとアイテムの目標数を書いておくと、集めた数が自動で増えていきます。Forge・Fabric・NeoForge、1.7.10〜26.3、前提 mod 不要。

hero:
  name: Inventory ToDo
  text: インベントリの横に ToDo リストを。友だちと共有も。
  tagline: メモとアイテムの目標数を書いておくと、集めた数が自動で増えていきます。Forge・Fabric・NeoForge の 1.7.10〜26.3 に対応。どんな modpack でも使えて、前提 mod は不要です。
  image:
    src: /images/icon_128.png
    alt: Inventory ToDo のアイコン
  actions:
    - theme: brand
      text: はじめる
      link: /ja/guide/getting-started
    - theme: alt
      text: パネルの使い方
      link: /ja/guide/panel
    - theme: alt
      text: 共有
      link: /ja/guide/sharing

features:
  - title: メモとアイテム目標
    details: 何でも書けるメモと、「鉄インゴット 64 個」のようなアイテム目標を 1 つのリストで管理できます。
    link: /ja/guide/panel
  - title: 所持数を自動でカウント
    details: インベントリ（と開いているチェスト）の中身から [32/64] のように表示し、目標に届くと自動でチェックが付きます。
    link: /ja/guide/goals
  - title: アイテムの追加がすぐできる
    details: インベントリで Alt+クリック、アイテムを持ってパネルをクリック、名前や ID で検索、JEI / EMI / REI / NEI からドラッグ。
    link: /ja/guide/adding-items
  - title: レシピの材料を追加
    details: アイテムのアイコンを Ctrl+クリックすると、作業台レシピの材料を「あと必要な数」に合わせて追加します。
    link: /ja/guide/recipe-ingredients
  - title: HUD
    details: プレイ中も未完了の行を画面に表示。初期状態でオン、インベントリを開いている間はドラッグで移動できます。
    link: /ja/guide/hud
  - title: 友だちと共有
    details: "1.3.0+: どのサーバーでもプレイヤーに行を送れて、リストのコピー＆貼り付けもできます。サーバーに mod があればチームの共有リストも。"
    link: /ja/guide/sharing
  - title: サーバーの OP・マップ制作者向け
    details: "1.4.0+: OP やコマンドブロックが、文字・アイテム・チェストの中身からプレイヤーのリストにクエストを書き込み、ボスを倒したら完了にできます。"
    link: /ja/guide/admins
---

<div class="vp-doc" style="max-width: 960px; margin: 48px auto 0; padding: 0 24px;">

## 動いているところ

![Inventory ToDo の動作：アイテム目標の追加、ホイールで目標数を変更、プレイ中は HUD でカウント、達成した行にチェック](/images/hero-v2.gif)

## 友だちと共有

友だちと 1 つの**共有リスト**を使えます。みんなが持っているアイテムが同じ目標にまとめて数えられ、行にカーソルを合わせると誰が何個持ってきたかが分かります。招待はパネルからワンクリック。行を送る・リストをコピーするのはどのサーバーでも使えます。共有リストはサーバーにもこの mod が必要です。くわしくは [共有](/ja/guide/sharing) を見てください。

![2 人で 1 つの共有リスト：Alex がチェストに鉄インゴットを入れると HUD の共有目標が増え、行にカーソルを合わせると誰が何個持ってきたかが分かる](/images/share-v2.gif)

## 動画

<iframe style="width: 100%; aspect-ratio: 16 / 9; border: 0; border-radius: 8px;" src="https://www.youtube-nocookie.com/embed/wbStnT5S_GQ" title="Inventory ToDo: A To-Do List Next to Your Inventory | Minecraft Mod Showcase" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share" referrerpolicy="strict-origin-when-cross-origin" allowfullscreen></iframe>

[YouTube で見る](https://youtu.be/wbStnT5S_GQ) · [junjun Lab チャンネルのほかの動画](https://www.youtube.com/@junjun_lab)

## どこから読むか

| やりたいこと | 読むページ |
|---|---|
| インストールしたい | [インストール](/ja/guide/getting-started)、[対応バージョン](/ja/reference/versions) |
| 基本を知りたい | [パネル](/ja/guide/panel)、[アイテムの追加](/ja/guide/adding-items)、[目標数とカウント](/ja/guide/goals) |
| 友だちと使いたい | [共有](/ja/guide/sharing)、[コマンド](/ja/reference/commands) |
| サーバーを運営する・マップを作る | [サーバーの OP・マップ制作者向け](/ja/guide/admins)、[サーバー設定](/ja/reference/server-config) |
| 見た目を変えたい | [設定とキー割り当て](/ja/reference/settings)、[パネルの位置と最小化](/ja/guide/positions)、[HUD](/ja/guide/hud) |

**ダウンロード:** [Modrinth](https://modrinth.com/mod/inventory-todo) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/inventory-todo) · [ソースコード](https://github.com/junjun1z/inventory-todo)

::: tip バージョンについて
この wiki は **Inventory ToDo 1.4.1** の内容です。<Badge type="tip" text="1.4.0+" /> や <Badge type="tip" text="1.3.0+" /> の付いた項目は、そのバージョンで追加された機能です。
:::

</div>
