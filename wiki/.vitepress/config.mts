import { defineConfig, type DefaultTheme } from 'vitepress'

const repo = 'https://github.com/junjun1z/inventory-todo'

// Sidebar per language; prefix is '' (English) or '/ja'
function sidebar(p: string, t: Record<string, string>): DefaultTheme.Sidebar {
  return [
    {
      text: t.start,
      items: [
        { text: t.intro, link: `${p}/guide/` },
        { text: t.install, link: `${p}/guide/getting-started` },
      ],
    },
    {
      text: t.using,
      items: [
        { text: t.panel, link: `${p}/guide/panel` },
        { text: t.adding, link: `${p}/guide/adding-items` },
        { text: t.goals, link: `${p}/guide/goals` },
        { text: t.ingredients, link: `${p}/guide/recipe-ingredients` },
        { text: t.hud, link: `${p}/guide/hud` },
        { text: t.positions, link: `${p}/guide/positions` },
        { text: t.sharing, link: `${p}/guide/sharing` },
        { text: t.admins, link: `${p}/guide/admins` },
      ],
    },
    {
      text: t.reference,
      items: [
        { text: t.settings, link: `${p}/reference/settings` },
        { text: t.commands, link: `${p}/reference/commands` },
        { text: t.server, link: `${p}/reference/server-config` },
        { text: t.versions, link: `${p}/reference/versions` },
      ],
    },
    {
      text: t.more,
      items: [{ text: t.faq, link: `${p}/faq` }],
    },
  ]
}

// VitePress' default heading slugify, plus NFC at the end: the default NFKD step splits Japanese
// kana such as "プ" into two code points, so "#プレイヤー..." links written in the pages never matched.
const rControl = /[\u0000-\u001f]/g
const rSpecial = /[\s~`!@#$%^&*()\-_+=[\]{}|\\;:"'“”‘’<>,.?/]+/g
const rCombining = /[\u0300-\u036F]/g
function slugify(str: string): string {
  return str
    .normalize('NFKD')
    .replace(rCombining, '')
    .replace(rControl, '')
    .replace(rSpecial, '-')
    .replace(/-{2,}/g, '-')
    .replace(/^-+|-+$/g, '')
    .replace(/^(\d)/, '_$1')
    .toLowerCase()
    .normalize('NFC')
}

const en = {
  start: 'Getting started', intro: 'What is Inventory ToDo?', install: 'Installation',
  using: 'Using the mod', panel: 'The panel', adding: 'Adding items', goals: 'Goals and counting',
  ingredients: 'Recipe ingredients', hud: 'HUD', positions: 'Panel position & minimize', sharing: 'Sharing (1.3.0+)', admins: 'For server admins & map makers (1.4.0+)',
  reference: 'Reference', settings: 'Settings & key bindings', commands: 'Commands', server: 'Server settings',
  versions: 'Supported versions', more: 'More', faq: 'FAQ',
}

const ja = {
  start: 'はじめに', intro: 'Inventory ToDo とは', install: 'インストール',
  using: '使い方', panel: 'パネル', adding: 'アイテムの追加', goals: '目標数とカウント',
  ingredients: 'レシピの材料', hud: 'HUD', positions: 'パネルの位置と最小化', sharing: '共有 (1.3.0+)', admins: 'サーバー管理者・マップ制作者向け (1.4.0+)',
  reference: 'リファレンス', settings: '設定とキー割り当て', commands: 'コマンド', server: 'サーバー設定',
  versions: '対応バージョン', more: 'その他', faq: 'よくある質問',
}

export default defineConfig({
  title: 'Inventory ToDo Wiki',
  description: 'Documentation for the Minecraft mod Inventory ToDo',
  cleanUrls: true,
  srcExclude: ['README.md'],
  markdown: { anchor: { slugify } },
  lastUpdated: false,
  head: [['link', { rel: 'icon', type: 'image/png', href: '/favicon.png' }]],
  themeConfig: {
    logo: '/images/icon_128.png',
    search: {
      provider: 'local',
      options: {
        locales: {
          ja: {
            translations: {
              button: { buttonText: '検索', buttonAriaLabel: '検索' },
              modal: {
                noResultsText: '見つかりませんでした',
                resetButtonTitle: 'リセット',
                footer: { selectText: '選択', navigateText: '移動', closeText: '閉じる' },
              },
            },
          },
        },
      },
    },
    socialLinks: [{ icon: 'github', link: repo }],
  },
  locales: {
    root: {
      label: 'English',
      lang: 'en-US',
      themeConfig: {
        nav: [
          { text: 'Guide', link: '/guide/' },
          { text: 'Sharing', link: '/guide/sharing' },
          { text: 'Settings', link: '/reference/settings' },
          { text: 'Commands', link: '/reference/commands' },
          { text: 'FAQ', link: '/faq' },
        ],
        sidebar: sidebar('', en),
        outline: { level: [2, 3], label: 'On this page' },
        footer: { message: 'Inventory ToDo by junjun1z. MIT License.' },
      },
    },
    ja: {
      label: '日本語',
      lang: 'ja-JP',
      link: '/ja/',
      title: 'Inventory ToDo Wiki',
      description: 'Minecraft mod「Inventory ToDo」のドキュメント',
      themeConfig: {
        nav: [
          { text: 'ガイド', link: '/ja/guide/' },
          { text: '共有', link: '/ja/guide/sharing' },
          { text: '設定', link: '/ja/reference/settings' },
          { text: 'コマンド', link: '/ja/reference/commands' },
          { text: 'よくある質問', link: '/ja/faq' },
        ],
        sidebar: sidebar('/ja', ja),
        outline: { level: [2, 3], label: 'このページの内容' },
        docFooter: { prev: '前のページ', next: '次のページ' },
        darkModeSwitchLabel: 'ダークモード',
        sidebarMenuLabel: 'メニュー',
        returnToTopLabel: 'ページの先頭へ',
        langMenuLabel: '言語',
        footer: { message: 'Inventory ToDo by junjun1z. MIT License.' },
      },
    },
  },
})
