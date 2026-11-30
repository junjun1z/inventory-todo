"""Strings for the movable HUD (1.3). Same structure as translations_share.py; merged into both outputs."""

LANGS = ["en_US", "ja_JP", "zh_CN", "zh_TW", "ko_KR", "ru_RU", "de_DE", "fr_FR", "es_ES", "pt_BR"]

# key, then one value per language in LANGS order
ROWS = [
    ("hud_pos.free",
     "Free (dragged)", "自由（ドラッグ）", "自由（拖动）", "自由（拖曳）", "자유 (드래그)", "Свободно (перетащить)",
     "Frei (gezogen)", "Libre (glissé)", "Libre (arrastrado)", "Livre (arrastado)"),
    ("hud.ghost",
     "HUD - drag to move", "HUD - ドラッグで移動", "HUD - 拖动以移动", "HUD - 拖曳以移動", "HUD - 드래그해서 이동",
     "HUD - перетащите", "HUD - zum Verschieben ziehen", "HUD - glisser pour déplacer", "HUD - arrastra para mover",
     "HUD - arraste para mover"),
    ("help.hud_drag",
     "While the inventory is open, drag the HUD's frame to move it",
     "インベントリを開いている間は HUD の枠をドラッグして移動できます",
     "打开物品栏时，拖动 HUD 的边框即可移动它",
     "開啟物品欄時，拖曳 HUD 的外框即可移動它",
     "인벤토리가 열려 있을 때 HUD 테두리를 드래그해서 옮길 수 있습니다",
     "Пока инвентарь открыт, рамку HUD можно перетащить",
     "Bei offenem Inventar den HUD-Rahmen ziehen, um ihn zu verschieben",
     "Inventaire ouvert : glissez le cadre du HUD pour le déplacer",
     "Con el inventario abierto, arrastra el marco del HUD para moverlo",
     "Com o inventário aberto, arraste a moldura do HUD para movê-lo"),
]

KEYS = [r[0] for r in ROWS]
T = {}
for _i, _lang in enumerate(LANGS):
    T[_lang] = []
    for _r in ROWS:
        assert len(_r) == 1 + len(LANGS), _r[0]
        T[_lang].append(_r[1 + _i])
