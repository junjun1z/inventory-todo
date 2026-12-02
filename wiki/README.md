# Inventory ToDo Wiki

Documentation site for Inventory ToDo, built with [VitePress](https://vitepress.dev/). English is the default language (site root), Japanese is under `/ja/` with the same page structure.

The published copy is part of the junjun lab site (https://junjun-lab.vercel.app/inventory-todo/), which pulls this folder from the `main` branch and builds it together with the other mod wikis. Links and image paths here are written from this wiki's own root (`/guide/...`, `/images/...`); the hub build rewrites them.

## Local preview

Requires Node.js 18 or newer.

```
cd wiki
npm install
npm run docs:dev       # live preview at http://localhost:5173
npm run docs:build     # static site in wiki/.vitepress/dist
```

## Layout

```
wiki/
  .vitepress/config.mts   site config: languages, navigation, sidebars, local search
  public/                 static files (images/, favicon.png), served from the site root
  index.md                English home page
  guide/ reference/ faq.md   English pages
  ja/                     Japanese pages, same file names as the English ones
```

When you add a page, add it in both languages and to both sidebars (`sidebar()` in `.vitepress/config.mts` builds them from one list). Screenshots come from `docs/screenshots/` and `docs/shots-1.3/`, converted to WebP.
