"""Strings for the grouped /invtodo help (1.4): group titles, short command descriptions, hover and hint lines.
Order of values: en_US, ja_JP, zh_CN, zh_TW, ko_KR, ru_RU, de_DE, fr_FR, es_ES, pt_BR.
"""

LANGS = ["en_US", "ja_JP", "zh_CN", "zh_TW", "ko_KR", "ru_RU", "de_DE", "fr_FR", "es_ES", "pt_BR"]

ROWS = [
    # ---- group titles
    ("help.cat.list", "My list", "自分のリスト", "我的列表", "我的清單", "내 목록", "Мой список", "Meine Liste", "Ma liste", "Mi lista", "Minha lista"),
    ("help.cat.switch", "Switching lists", "リストの切り替え", "切换列表", "切換清單", "목록 전환", "Переключение списков", "Listen wechseln",
     "Changer de liste", "Cambiar de lista", "Trocar de lista"),
    ("help.cat.sharelist", "Shared lists", "共有リスト", "共享列表", "共享清單", "공유 목록", "Общие списки", "Geteilte Listen", "Listes partagées",
     "Listas compartidas", "Listas compartilhadas"),
    ("help.cat.other", "Other", "その他", "其他", "其他", "기타", "Прочее", "Sonstiges", "Autres", "Otros", "Outros"),
    ("help.cat.oprows", "OP: rows", "OP: 行", "OP：行", "OP：列", "OP: 줄", "OP: строки", "OP: Zeilen", "OP : lignes", "OP: filas", "OP: linhas"),
    ("help.cat.oplist", "OP: list management", "OP: リストの管理", "OP：列表管理", "OP：清單管理", "OP: 목록 관리", "OP: управление списками",
     "OP: Listen verwalten", "OP : gestion des listes", "OP: gestión de listas", "OP: gerenciar listas"),
    ("help.cat.opconfig", "OP: settings", "OP: 設定", "OP：设置", "OP：設定", "OP: 설정", "OP: настройки", "OP: Einstellungen", "OP : réglages",
     "OP: ajustes", "OP: configurações"),

    # ---- short descriptions (one line per command)
    ("help.cmd.add", "add rows to the list shown (item, text or the container you look at)", "表示中のリストに行を追加（アイテム・テキスト・見ているコンテナ）",
     "向当前列表添加行（物品、文字或你看着的容器）", "向目前清單新增列（物品、文字或你看著的容器）", "현재 목록에 줄 추가 (아이템, 텍스트, 보고 있는 보관함)",
     "добавить строки в текущий список (предмет, текст или контейнер перед вами)", "Zeilen zur angezeigten Liste hinzufügen (Gegenstand, Text oder Behälter vor dir)",
     "ajouter des lignes à la liste affichée (objet, texte ou conteneur regardé)", "añadir filas a la lista mostrada (objeto, texto o el contenedor que miras)",
     "adicionar linhas à lista mostrada (item, texto ou o contêiner que você olha)"),
    ("help.cmd.remove_chest", "remove exactly the rows add chest would add", "add chest で増える行をちょうど削除", "删除 add chest 会添加的那些行",
     "刪除 add chest 會新增的那些列", "add chest가 추가할 줄을 그대로 삭제", "удалить ровно те строки, что добавил бы add chest",
     "genau die Zeilen entfernen, die add chest hinzufügen würde", "retirer exactement les lignes qu'ajouterait add chest",
     "quitar exactamente las filas que añadiría add chest", "remover exatamente as linhas que add chest adicionaria"),
    ("help.cmd.help", "this help", "このヘルプ", "此帮助", "此說明", "이 도움말", "эта справка", "diese Hilfe", "cette aide", "esta ayuda", "esta ajuda"),
    ("help.cmd.help_group", "only one group", "1 つのグループだけ表示", "只显示一个分组", "只顯示一個分組", "한 그룹만 표시", "только одна группа",
     "nur eine Gruppe", "un seul groupe", "solo un grupo", "só um grupo"),
    ("help.cmd.opadd", "add rows to players' lists or shared / server lists", "プレイヤーのリストや共有・サーバーのリストに行を追加",
     "向玩家列表或共享 / 服务器列表添加行", "向玩家清單或共享 / 伺服器清單新增列", "플레이어 목록이나 공유·서버 목록에 줄 추가",
     "добавить строки в списки игроков, общие или серверные", "Zeilen zu Spielerlisten oder geteilten / Serverlisten hinzufügen",
     "ajouter des lignes aux listes des joueurs, partagées ou du serveur", "añadir filas a listas de jugadores, compartidas o del servidor",
     "adicionar linhas às listas dos jogadores, compartilhadas ou do servidor"),
    ("help.cmd.opdone", "mark rows done (quests)", "行を完了にする（クエスト）", "将行标为完成（任务）", "將列標為完成（任務）", "줄을 완료로 표시 (퀘스트)",
     "отметить строки выполненными (квесты)", "Zeilen als erledigt markieren (Quests)", "marquer des lignes comme faites (quêtes)",
     "marcar filas como hechas (misiones)", "marcar linhas como feitas (missões)"),
    ("help.cmd.opundone", "mark rows not done again", "行を未完了に戻す", "将行改回未完成", "將列改回未完成", "줄을 다시 미완료로", "снова отметить строки невыполненными",
     "Zeilen wieder als offen markieren", "remettre des lignes à faire", "volver a marcar filas como pendientes", "marcar linhas como pendentes de novo"),
    ("help.cmd.oplist.create", "new server list (no owner)", "サーバーのリストを作る（オーナーなし）", "新建服务器列表（无所有者）", "新增伺服器清單（無擁有者）",
     "서버 목록 만들기 (소유자 없음)", "новый список сервера (без владельца)", "neue Serverliste (ohne Besitzer)", "nouvelle liste du serveur (sans propriétaire)",
     "nueva lista del servidor (sin dueño)", "nova lista do servidor (sem dono)"),
    ("help.cmd.oplist.createfor", "one server list per player, named <prefix><player>", "プレイヤーごとにサーバーのリストを作る（名前は <接頭辞><プレイヤー>）",
     "为每名玩家建一个服务器列表，名为 <前缀><玩家>", "為每名玩家建一個伺服器清單，名為 <前綴><玩家>", "플레이어마다 서버 목록 하나 (이름: <접두사><플레이어>)",
     "по списку сервера на игрока, имя <префикс><игрок>", "eine Serverliste pro Spieler, Name <Präfix><Spieler>",
     "une liste du serveur par joueur, nommée <préfixe><joueur>", "una lista del servidor por jugador, llamada <prefijo><jugador>",
     "uma lista do servidor por jogador, chamada <prefixo><jogador>"),
    ("help.cmd.oplist.add", "add players to a list (no invite needed)", "リストにプレイヤーを追加（招待なし）", "把玩家加入列表（无需邀请）", "把玩家加入清單（無需邀請）",
     "목록에 플레이어 추가 (초대 불필요)", "добавить игроков в список (без приглашения)", "Spieler zu einer Liste hinzufügen (ohne Einladung)",
     "ajouter des joueurs à une liste (sans invitation)", "añadir jugadores a una lista (sin invitación)", "adicionar jogadores a uma lista (sem convite)"),
    ("help.cmd.oplist.kick", "remove players from a list", "リストからプレイヤーを外す", "将玩家移出列表", "將玩家移出清單", "목록에서 플레이어 내보내기",
     "убрать игроков из списка", "Spieler aus einer Liste entfernen", "retirer des joueurs d'une liste", "quitar jugadores de una lista",
     "remover jogadores de uma lista"),
    ("help.cmd.oplist.rename", "rename a list", "リストの名前を変える", "重命名列表", "重新命名清單", "목록 이름 바꾸기", "переименовать список", "eine Liste umbenennen",
     "renommer une liste", "renombrar una lista", "renomear uma lista"),
    ("help.cmd.oplist.disband", "delete a list", "リストを削除", "删除列表", "刪除清單", "목록 삭제", "удалить список", "eine Liste löschen", "supprimer une liste",
     "borrar una lista", "apagar uma lista"),
    ("help.cmd.oplist.list", "all shared lists and server lists", "すべての共有リストとサーバーのリスト", "所有共享列表和服务器列表", "所有共享清單和伺服器清單",
     "모든 공유 목록과 서버 목록", "все общие и серверные списки", "alle geteilten Listen und Serverlisten", "toutes les listes partagées et du serveur",
     "todas las listas compartidas y del servidor", "todas as listas compartilhadas e do servidor"),
    ("help.cmd.oplist.members", "members of a list", "リストのメンバー", "列表的成员", "清單的成員", "목록의 멤버", "участники списка", "Mitglieder einer Liste",
     "membres d'une liste", "miembros de una lista", "membros de uma lista"),
    ("help.cmd.opconfig.screen", "open the server settings screen", "サーバー設定の画面を開く", "打开服务器设置界面", "開啟伺服器設定畫面", "서버 설정 화면 열기",
     "открыть экран настроек сервера", "den Bildschirm der Servereinstellungen öffnen", "ouvrir l'écran des réglages du serveur",
     "abrir la pantalla de ajustes del servidor", "abrir a tela de configurações do servidor"),
    ("help.cmd.opconfig.set", "show or change one setting", "1 つの設定を表示・変更", "查看或更改一项设置", "查看或變更一項設定", "설정 하나 보기·바꾸기",
     "показать или изменить одну настройку", "eine Einstellung anzeigen oder ändern", "afficher ou changer un réglage", "ver o cambiar un ajuste",
     "ver ou mudar uma configuração"),

    # ---- hint, hover, errors
    ("help.groups", "One group only: /invtodo help <group> (%s)", "1 つのグループだけ: /invtodo help <グループ>（%s）", "只看一个分组：/invtodo help <分组>（%s）",
     "只看一個分組：/invtodo help <分組>（%s）", "한 그룹만: /invtodo help <그룹> (%s)", "Только одна группа: /invtodo help <группа> (%s)",
     "Nur eine Gruppe: /invtodo help <Gruppe> (%s)", "Un seul groupe : /invtodo help <groupe> (%s)", "Solo un grupo: /invtodo help <grupo> (%s)",
     "Só um grupo: /invtodo help <grupo> (%s)"),
    ("help.click", "Click to put it in the chat", "クリックでチャット欄に入力", "点击填入聊天栏", "點擊填入聊天欄", "클릭하면 채팅창에 입력", "Нажмите, чтобы вставить в чат",
     "Klicken, um es in den Chat zu schreiben", "Cliquez pour l'écrire dans le chat", "Haz clic para ponerlo en el chat", "Clique para colocar no chat"),
    ("help.unknown", "Unknown help group '%s'. Groups: %s", "ヘルプのグループ「%s」はありません。グループ: %s", "没有帮助分组“%s”。分组：%s",
     "沒有說明分組「%s」。分組：%s", "도움말 그룹 '%s'이(가) 없습니다. 그룹: %s", "Нет группы справки «%s». Группы: %s", "Unbekannte Hilfegruppe '%s'. Gruppen: %s",
     "Groupe d'aide inconnu « %s ». Groupes : %s", "Grupo de ayuda desconocido '%s'. Grupos: %s", "Grupo de ajuda desconhecido '%s'. Grupos: %s"),
]

KEYS = [r[0] for r in ROWS]
T = {}
for _i, _lang in enumerate(LANGS):
    T[_lang] = []
    for _r in ROWS:
        assert len(_r) == 1 + len(LANGS), _r[0]
        T[_lang].append(_r[1 + _i])
