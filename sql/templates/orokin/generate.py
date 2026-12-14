"""为共用命令场景生成奥罗金晶庭主题。"""

from dataclasses import replace
from pathlib import Path

from material.generate import CSS as SHARED_CSS, RANKING_ART, RANK_EMBLEM, SCENES, bundled_art_uri, expr, prices
from theme_sql import statements as theme_statements

OROKIN_CSS = Path(__file__).with_name('card.css').read_text(encoding='utf-8').strip()

# 命令与用法共用题签。交易平台、游戏内商人和不同地区分别使用对应徽记。
EMBLEMS = {
    'arbitration': ('arbitration', 'ARBITRATION'),
    'efficient-arbitration': ('efficient', 'ARBITRATION'),
    'fissures': ('fissure', 'VOID FISSURES'),
    'steel-fissures': ('steel-fissure', 'STEEL PATH'),
    'void-storms': ('railjack', 'VOID STORMS'),
    'sorties': ('sortie', 'SORTIE'),
    'archon-hunts': ('archon', 'ARCHON HUNT'),
    'alerts': ('lotus', 'ALERTS'),
    'cycles': ('cycles', 'WORLD CYCLES'),
    'daily-deals': ('darvo', 'DAILY DEALS'),
    'flash-sales': ('flash', 'FLASH SALES'),
    'invasions': ('invasions', 'INVASIONS'),
    'steel-path': ('steel', 'THE STEEL PATH'),
    'nightwave': ('nightwave', 'NIGHTWAVE'),
    'news': ('news', 'WARFRAME'),
    'twitch-drops': ('twitch', 'TWITCH DROPS'),
    'construction-progress': ('construction', 'CONSTRUCTION'),
    'sentient-outposts': ('sentient', 'SENTIENT OUTPOSTS'),
    'clan-initiative': ('clan', 'CLAN INITIATIVE'),
    'circuit-normal': ('duviri', 'THE CIRCUIT'),
    'calendar-1999': ('calendar', 'HÖLLVANIA'),
    'void-trader': ('baro', 'BARO KI’TEER'),
    'vault-trader': ('aya', 'PRIME RESURGENCE'),
    'deep-archimedeas': ('necraloid', 'DEEP ARCHIMEDEA'),
    'hex-archimedeas': ('hex', 'TEMPORAL ARCHIMEDEA'),
    'descents': ('descents', 'DESCENDIA'),
    'events': ('events', 'EVENTS'),
    'global-upgrades': ('booster', 'BOOSTERS'),
    'in-game-market': ('trade', 'IN-GAME MARKET'),
    'temporary-activities': ('pager', 'COMMUNITY'),
    'ostrons': ('ostrons', 'CETUS'),
    'solaris': ('solaris', 'FORTUNA'),
    'entrati': ('entrati', 'NECRALISK'),
    'cavia': ('cavia', 'CAVIA'),
    'holdfasts': ('holdfasts', 'ZARIMAN TEN ZERO'),
    'hex-bounties': ('hex', 'THE HEX'),
    'syndicate-missions': ('syndicate', 'SYNDICATES'),
    'tau-bounties': ('tau', 'TAU · FORNAX'),
    'market': ('market', 'WARFRAME.MARKET'),
    'market-lich': ('market', 'WARFRAME.MARKET'),
    'market-riven': ('market', 'WARFRAME.MARKET'),
    'market:product-trend': ('market', 'WARFRAME.MARKET'),
    'market-batch-price': ('market', 'WARFRAME.MARKET'),
    'warframe-ranking': ('market', 'WARFRAME.MARKET'),
    'riven-price-trend': ('trend', 'RIVEN PRICES'),
    'relics': ('relic', 'VOID RELICS'),
    'translation': ('translation', 'TRANSLATION'),
    'forum-loadout': ('mod', 'LOADOUTS'),
    'kuva-missions': ('kuva', 'KUVA'),
    'steel-incursions': ('incursion', 'STEEL INCURSIONS'),
    'weapon-vendors': ('lich', 'LICH WEAPONS'),
    'status': ('starchart', 'SYSTEM STATUS'),
    'sign-in': ('sign-in', 'CHECK-IN'),
    'jm': ('jm', 'JM'),
    'riven-analyse': ('riven', 'RIVEN ANALYSIS'),
    'help': ('help', 'COMMANDS'),
    'watch-list': ('bell', 'SUBSCRIPTIONS'),
    'gold-trash': ('ducat', 'DUCATS'),
    'silver-trash': ('ducat', 'DUCATS'),
    'bind': ('bind', 'ACCOUNT LINK'),
    'wiki': ('codex', 'WARFRAME WIKI'),
    'riven-splice': ('splicer', 'RIVEN SPLICER'),
    'riven-splice:primary': ('splicer', 'RIVEN SPLICER'),
    'subscribe': ('subscribe', 'SUBSCRIBE'),
    'unsubscribe': ('unsubscribe', 'UNSUBSCRIBE'),
}


def picture(key):
    """按内置素材实际内容生成带版本的图片地址。"""
    return bundled_art_uri(f'orokin-{key}.webp')


def ranking_emblem():
    """渲染前按分类选出一枚徽记，避免浏览器同时预载整套排行素材。"""
    choices = []
    for asset in sorted(RANKING_ART.glob('*.webp')):
        if asset.stem != 'overview':
            choices.append(f'<span th:case="\'{asset.stem}\'" style="background-image:url(\'{picture(asset.stem)}\')"></span>')
    choices.append(f'<span th:case="*" style="background-image:url(\'{picture("market")}\')"></span>')
    return ('<span class="art rank-emblem" aria-hidden="true" th:switch="${rankingCategory}">'
            + ''.join(choices) + '</span>')


def document(card_scene):
    """保留场景的正文和动态物品图，替换页眉与报价中的来源标识。"""
    content = card_scene.content
    identity = OROKIN_CSS
    if RANK_EMBLEM in content:
        content = content.replace(RANK_EMBLEM, ranking_emblem())
        caption = 'WARFRAME.MARKET'
    else:
        key, caption = EMBLEMS[card_scene.art_key]
        if card_scene.title == 'Tenno大学习':
            caption = 'WEEKLY REWARDS'
        identity += f'\nmain {{ --command-picture: url("{picture(key)}"); }}'
    if card_scene.art_key == 'flash-sales':
        steam_quote = expr('if', "price['currencyKey'] == 'cny'")
        logo = f'<img class="steam-quote" data-nnm-template-art {steam_quote} src="{picture("steam")}" alt="">'
        source = "row['prices']"
        content = content.replace(prices(source), prices(source, logo))
    identity += f'\n.hero {{ --caption: "{caption}"; }}'
    css = f'@layer scene {{\n{SHARED_CSS}\n{card_scene.style}\n}}'
    return replace(card_scene, content=content).html('orokin', css, identity)


def statements(scene_keys, previous_documents=None):
    """安装晶庭主题或更新与旧版一致的内置模板。"""
    documents = {key: (SCENES[key].title, document(SCENES[key])) for key in scene_keys}
    return theme_statements('orokin', '奥罗金晶庭', '珍珠白晶面、绯红宝石与细金线的 Warframe 命令图片主题',
                            documents, previous_documents)
