#!/usr/bin/env python3
"""维护共用的命令场景内容，并生成 Material 默认主题补丁。"""
from csv import DictReader
from dataclasses import dataclass
from functools import cache
from hashlib import md5, sha256
from html import escape
from pathlib import Path
from urllib.parse import urlsplit

SOURCE = Path(__file__).resolve().parent
CSS = (SOURCE / 'card.css').read_text(encoding='utf-8').strip()
CURRENCY_CSS = (SOURCE.parent / 'currency.css').read_text(encoding='utf-8').strip()
COMMAND_IDENTITY_CSS = (SOURCE.parent / 'command-identity.css').read_text(encoding='utf-8').strip()
RANKING_ART = SOURCE.parent / 'ranking-art'
BUILT_IN_ART = SOURCE.parent / 'art'
RANKING_PALETTE = {
    'material-3': (
        'linear-gradient(153deg, #8292ec 0 29%, #4d5bbb 29% 66%, #343c84 66%)', 'none'),
    'apple': (
        'radial-gradient(ellipse at 33% 20%, #effaffdf, transparent 48%), '
        'linear-gradient(164deg, #74d5f1 4%, #237be9 54%, #234eae 86%, #4d54d4 100%)',
        'drop-shadow(0 1px 1px #2e62ad45)'),
    'worldstate': (
        'repeating-linear-gradient(132deg, transparent 0 5px, #d6f8ef36 5px 6px), '
        'linear-gradient(140deg, #5bbaa8 0 28%, #247f6b 28% 68%, #1b514f 68%)', 'none'),
}


def ranking_mask():
    """只把当前类别的蒙版交给 Chromium，避免预加载其他类别的图片。"""
    choices = []
    for asset in sorted(RANKING_ART.glob('*.webp'), key=lambda path: (path.stem == 'overview', path.stem)):
        case = '*' if asset.stem == 'overview' else f"'{asset.stem}'"
        version = sha256(asset.read_bytes()).hexdigest()[:12]
        uri = f'/api/bot-template-assets/built-in/rank-mask-{asset.name}?v={version}'
        choices.append(f'<style th:case="{case}">.hero[data-ranking-category] {{ --ranking-symbol: url("{uri}"); }}</style>')
    if not (RANKING_ART / 'overview.webp').is_file():
        raise ValueError('缺少市场排行分类徽记')
    return '<th:block th:switch="${rankingCategory}">' + ''.join(choices) + '</th:block>'


def ranking_art_css(layout):
    """用主题配色绘制选中的官方轮廓。"""
    paint, edge = RANKING_PALETTE[layout]
    return """
.hero[data-ranking-category] { position: relative; isolation: isolate; overflow: hidden; }
.hero[data-ranking-category] .art.rank-emblem {
  position: relative; flex: none; border: 0; border-radius: 0; padding: 0; box-shadow: none;
  inline-size: clamp(44px, 7vw, 66px); block-size: clamp(44px, 7vw, 66px);
  background: transparent; filter: var(--ranking-edge);
}
.hero[data-ranking-category] .rank-emblem::before {
  content: ""; position: absolute; inset: 0;
}
.hero[data-ranking-category] .rank-emblem::before, .hero[data-ranking-category] .rank-watermark {
  background: var(--ranking-paint); mask: var(--ranking-symbol) center / contain no-repeat;
}
.hero[data-ranking-category] .rank-watermark {
  filter: blur(1.3px); opacity: var(--command-watermark-opacity, .17);
}
.hero[data-ranking-category] > :not(.rank-watermark) { position: relative; z-index: 1; }
.equipment-ranking .rank-art-slot .art { border: 0; background: transparent; box-shadow: none; padding: 0; }
""" + f'\n.hero[data-ranking-category] {{ --ranking-paint: {paint}; --ranking-edge: {edge}; }}'


@cache
def bundled_art_uri(file_name):
    """写入内置素材的相对 URI，内容摘要用来切换缓存版本。"""
    revision = sha256((BUILT_IN_ART / file_name).read_bytes()).hexdigest()[:12]
    return f'/api/bot-template-assets/built-in/{file_name}?v={revision}'


MARKET_HEADER_CSS = """
.hero.market-item-hero {
  display: grid; align-items: center; gap: 0;
  grid-template-columns: minmax(0, 1fr) auto auto;
  grid-template-areas: "title artwork meta";
}
.market-item-hero:has(> .hero-description) {
  grid-template-areas: "title artwork meta" "description artwork meta";
  row-gap: 5px;
}
.market-item-hero > .heading { grid-area: title; min-width: 0; }
.market-item-hero > .heading > div { min-width: 0; overflow-wrap: anywhere; }
.market-item-hero > .hero-description {
  grid-area: description; margin: 0; font-size: 18px; line-height: 1.4; font-weight: 500; color: var(--muted);
  overflow-wrap: anywhere;
}
.market-item-art {
  grid-area: artwork; display: grid; place-items: center;
  inline-size: clamp(74px, 10vw, 110px); aspect-ratio: 1; margin-inline-start: 16px;
  padding: 4px; background: color-mix(in srgb, var(--card) 68%, transparent);
  border: 1px solid var(--line); border-radius: 13px;
}
.market-item-art > img { width: 100%; height: 100%; object-fit: contain; }
.market-hero-meta { grid-area: meta; min-width: 0; display: grid; justify-items: end; gap: 6px; }
.market-hero-meta:empty { display: none; }
.market-hero-meta:not(:empty) { max-inline-size: min(31vw, 268px); margin-inline-start: 14px; }
.market-hero-meta > .chip { text-align: end; white-space: normal; }
.market-hero-meta > .command-usage { margin: 0; }
@media (max-width: 660px) {
  .hero.market-item-hero { grid-template-columns: minmax(0, 1fr) auto; grid-template-areas: "title artwork" "meta meta"; }
  .hero.market-item-hero:has(> .hero-description) {
    grid-template-areas: "title artwork" "description description" "meta meta";
  }
  .market-item-art { margin-inline-start: 10px; }
  .market-hero-meta:not(:empty) {
    display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap;
    max-inline-size: none; margin: 6px 0 0;
  }
  .market-hero-meta > .chip { margin-inline-start: auto; }
}
"""
COMMAND_ACCENTS = {
    code: color for color, codes in {
        'blue': 'fissures void-storms holdfasts market market-batch-price warframe-ranking relics wiki',
        'teal': 'alerts tau-bounties cavia solaris cycles arbitration efficient-arbitration syndicate-missions global-upgrades',
        'gold': 'steel-path steel-fissures steel-incursions ostrons void-trader entrati daily-deals flash-sales vault-trader gold-trash',
        'olive': 'calendar-1999 hex-bounties hex-archimedeas circuit construction-progress clan-initiative',
        'violet': 'market-riven riven-analyse riven-price-trend riven-splice deep-archimedeas descents nightwave twitch-drops',
        'red': 'market-lich sorties archon-hunts invasions kuva-missions sentient-outposts weapon-vendors',
    }.items() for code in codes.split()
}
SCENES = {}


def load_command_art():
    """检查固定徽记清单；编译命令模板时只写入已核对的素材地址。"""
    urls = {}
    with (SOURCE.parent / 'command-art.tsv').open(encoding='utf-8', newline='') as source:
        rows = DictReader(source, delimiter='\t')
        if rows.fieldnames != ['command_code', 'asset_path', 'url']:
            raise ValueError('命令徽记清单列必须为 command_code、asset_path、url')
        for row in rows:
            key, asset_path, url = row['command_code'], row['asset_path'], row['url']
            if not key or not asset_path or not url or key in urls:
                raise ValueError(f'命令徽记清单第 {rows.line_num} 行缺少字段或命令重复')
            parsed = urlsplit(url)
            if (parsed.scheme != 'https' or not parsed.hostname or parsed.username or parsed.password
                    or any(character.isspace() for character in url)):
                raise ValueError(f'命令徽记 {key} 的素材须使用固定 HTTPS 地址')
            urls[key] = url
    return urls


COMMAND_ART = load_command_art()


@dataclass(frozen=True)
class CardScene:
    """各主题共用的 Thymeleaf 内容及场景专用排版。"""

    title: str
    content: str
    style: str
    accent: str | None = None
    art_key: str | None = None

    def html(self, layout, css, identity_css=None):
        """将场景和主题样式合成可独立存储及渲染的 HTML。"""
        title = escape(self.title)
        if 'class="price-value"' in self.content:
            css = f'{css}\n\n{CURRENCY_CSS}'
        accent = ''
        mask = ''
        if identity_css is None:
            if 'data-nnm-template-art' in self.content or 'rank-emblem' in self.content:
                css = f'{css}\n\n{COMMAND_IDENTITY_CSS}'
            if self.art_key:
                picture = bundled_art_uri(f"{self.art_key.replace(':', '_')}.webp")
                css = f'{css}\nmain {{ --command-picture: url("{picture}"); }}'
            if 'rank-emblem' in self.content:
                mask = ranking_mask()
                css = f'{css}\n\n{ranking_art_css(layout)}'
        if self.accent:
            accent = f' data-nnm-accent="{self.accent}"'
        if 'market-item-hero' in self.content:
            css = f'{css}\n\n{MARKET_HEADER_CSS}'
        if identity_css is not None:
            css = f'{css}\n\n{identity_css}'
        return f'''<!doctype html>
<html lang="zh-CN" xmlns:th="http://www.thymeleaf.org"><head>
<meta charset="UTF-8">
<meta name="nnm-card-layout" content="{layout}">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title}</title>
<style>
{css}
</style>{mask}</head><body><main{accent}>
{self.content}
</main></body></html>'''


# 参数规则跟随模板保存，插件只需提供当前别名或查询对应的示例。
RESULT_HINTS = {
    ('arbitration', 'primary'): '今天 / 明天 · 评级、任务和地点可组合',
    ('relics', 'primary'): '按遗物、奖励或掉落地点查找，页码放最后',
    ('gold-trash', 'primary'): '按名称筛选金档，也可只输入页码',
    ('silver-trash', 'primary'): '按名称筛选银档，也可只输入页码',
    ('kuva-missions', 'primary'): '按任务类型或节点筛选当前赤毒任务',
    ('steel-incursions', 'primary'): '按任务、节点、星球或阵营筛选钢铁侵袭',
    ('market', 'product-trend'): '默认 90 天，可选 48H、满级',
    ('market-lich', 'primary'): '输入玄骸武器名，末尾可加页码',
    ('market-batch-price', 'primary'): '物品用逗号或换行分隔，也可附图或引用截图',
    ('forum-loadout', 'primary'): '支持关键词、标题、分类和标签，多个条件用空格分隔',
    ('translation', 'primary'): '可输入中文、英文或完整语言键',
    ('riven-price-trend', 'primary'): '按武器名查询近七日紫卡低价挂牌走势',
    ('riven-analyse', 'primary'): '附上或引用紫卡截图，也可输入卡面文字',
    ('jm', 'catalog'): '作品号后加 p页码、章节序号或 zip',
}


def command_usage(tag, style='command-usage', hint=None):
    if hint:
        return (f'<{tag} class="{style}"><strong>用法</strong><div>'
                + f'<span>{escape(hint)}</span>' + p('commandUsage') + f'</div></{tag}>')
    return (f'<{tag} class="{style}" {expr("if", "commandUsage != null")}>'
            + '<strong>用法</strong>' + p('commandUsage') + f'</{tag}>')


RANK_EMBLEM = '<span class="art rank-emblem" aria-hidden="true"></span>'


def card_content(code, scene, title, body, subtitle, tag, subject_image, show_heading, usage_in_header, description,
                 usage_in_body, hero_details):
    hint = RESULT_HINTS.get((code, scene))
    usage_footer = '' if usage_in_header or usage_in_body else command_usage('footer', hint=hint)
    if not show_heading:
        return f'{body}\n{usage_footer}'
    subtitle_html = f'<p {expr("text", subtitle)}></p>' if subtitle else ''
    tag_html = f'<span class="chip" {expr("text", tag)}></span>' if tag else ''
    use_ranking_category = code == 'warframe-ranking' and scene == 'primary'
    emblem = RANK_EMBLEM if use_ranking_category else command_title_icon()
    heading = f'<div class="heading">{emblem}<div><h1>{escape(title)}</h1>{subtitle_html}</div></div>'
    hero_class = 'hero hero-with-usage' if usage_in_header else 'hero'
    hero_description = ''
    if description:
        hero_description = p(description, 'hero-description', f'!#strings.isEmpty({description})')
    header_usage = command_usage('aside', hint=hint) if usage_in_header else ''
    item_art = ''
    if subject_image:
        hero_class = 'hero market-item-hero'
        subject_image = f'({subject_image})'
        item_art = (f'<span class="market-item-art" data-nnm-optional-art {expr("if", image_url_condition(subject_image))}>'
                    + img(subject_image) + '</span>')
        tag_html = f'<span class="chip" {expr("if", f"!#strings.isEmpty({tag})")} {expr("text", tag)}></span>' if tag else ''
        tag_html = f'<div class="market-hero-meta">{header_usage}{tag_html}</div>'
        header_usage = ''
    watermark = ('<span class="rank-watermark" aria-hidden="true"></span>'
                 if use_ranking_category else command_watermark())
    ranking_attr = (' data-ranking-category="overview" '
                    'th:attr="data-ranking-category=${rankingCategory ?: \'overview\'}"'
                    if use_ranking_category else '')
    hero = (f'<header class="{hero_class}"{ranking_attr}>'
            f'{heading}{hero_details}{hero_description}{item_art}{header_usage}{tag_html}{watermark}</header>\n')
    return f'{hero}{body}\n{usage_footer}'


def expr(name, value):
    if name in ('each', 'with'):
        separator = ' : ' if name == 'each' else '='
        local, rhs = value.split(separator, 1)
        value = local + separator + '${' + rhs + '}'
    else:
        value = '${' + value + '}'
    return f'th:{name}="{escape(value, quote=True)}"'


def p(value, style='', on=None):
    style_attr = f' class="{style}"' if style else ''
    return f'<p{style_attr} {expr("if", on or (value + " != null"))} {expr("text", value)}></p>'


def notice(value='notice'):
    return p(value, 'notice')


def h(value, level=2, mark_raw_reference=False):
    raw = ''
    if mark_raw_reference:
        is_path = f"({value}) != null and #strings.startsWith({value}, '/Lotus/')"
        raw = ' ' + expr('classappend', f"{is_path} ? 'raw-reference' : null")
    return f'<h{level}{raw} {expr("text", value)}></h{level}>'


def image_url_condition(value):
    return f"{value} != null and ({value}.startsWith('https://') or {value}.startsWith('http://localhost:') or {value}.startsWith('data:image/'))"


def img(value, style='thumb'):
    safe_image = image_url_condition(value)
    return f'<img class="{style}" {expr("if", safe_image)} {expr("src", value)} alt="">'


def command_art_key(code, scene):
    """有专属场景素材时使用该素材，否则沿用命令徽记。"""
    if code == 'weekly-rewards':
        return 'calendar-1999'
    if code == 'circuit':
        return 'circuit-normal'  # 沿用双衍王境徽记，素材标识与命令编码独立。
    key = f'{code}:{scene}'
    if key in COMMAND_ART:
        return key
    if code not in COMMAND_ART:
        raise ValueError(f'命令 {code} 缺少徽记素材')
    return code


def command_title_icon(condition=None):
    """标题徽记和水印复用同一个本地游戏图案。"""
    visible = ' ' + expr('if', condition) if condition else ''
    return f'<span class="art command-icon" data-nnm-template-art aria-hidden="true"{visible}></span>'


def command_watermark():
    """由主题使用相同的游戏图案绘制页眉水印。"""
    return '<span class="command-watermark" aria-hidden="true"></span>'


def fields(row, details, platinum_fields=()):
    if not details:
        return ''
    cells = []
    for key, label in details:
        value = f"{row}['{key}']"
        field = (f'<dd>{platinum_price(value)}</dd>' if key in platinum_fields else f'<dd {expr("text", value)}></dd>')
        cells.append(f'<div {expr("if", value + " != null")}><dt>{escape(label)}</dt>{field}</div>')
    return '<dl>' + ''.join(cells) + '</dl>'


def list_text(var, source, ordered=False):
    elem = 'ol' if ordered else 'ul'
    return f'<{elem} {expr("if", source + " != null")}><li {expr("each", var + " : " + source)} {expr("text", var)}></li></{elem}>'


def records(source, body, var='row', layout='', row_class='', condition=None, bind=None, limit=None):
    """用同一列表容器展示记录，每条记录占整行。"""
    visible = condition or f'{source} != null and !{source}.isEmpty()'
    binding = ' ' + expr('with', bind) if bind else ''
    bounded = ' ' + expr('if', f'pos.index < {limit}') if limit else ''
    return (f'<div class="grid record-list {layout}" role="list" data-nnm-fixed-columns {expr("if", visible)}>'
            f'<article class="record-row {row_class}" role="listitem" '
            f'{expr("each", var + ", pos : " + source)}{bounded}{binding}>{body}</article></div>')


def more_items(source, limit):
    """说明图片预览还有多少未展开的记录。"""
    return p(f"'另有 ' + ({source}.size() - {limit}) + ' 项'", 'preview-more',
        f'{source} != null and {source}.size() > {limit}')


def price_value(text, amount, icon, qualifier=None):
    """图标可用时露出金额和必要的报价说明，素材失效时显示完整文字。"""
    condition = ' ' + expr('if', f'({amount}) != null') if amount else ''
    number = f'<span {expr("text", amount)}></span>' if amount else ''
    note = (f'<small class="price-qualifier" {expr("if", f"!#strings.isEmpty({qualifier})")} '
            f'{expr("text", qualifier)}></small>') if qualifier else ''
    return (f'<span class="price-value"><span class="price-text" {expr("text", text)}></span>'
            f'<span class="price-with-icon" role="img" hidden{condition} {expr("aria-label", text)}>'
            f'{number}<span class="price-art" data-nnm-optional-art>{img(icon, "currency-icon")}</span>{note}'
            '</span></span>')


def platinum_price(value):
    amount = "moneyText != null and #strings.endsWith(moneyText, ' 白金') ? #strings.substringBefore(moneyText, ' 白金') : null"
    return (f'<th:block {expr("with", "moneyText=" + value)}>'
            + price_value('moneyText', amount, 'platinumIcon') + '</th:block>')


def prices(source, prefix='', identify=False):
    identity = ' th:attr="data-currency=${price[&quot;currencyKey&quot;]}"' if identify else ''
    price = price_value("price['displayText']", "price['amountText']", "price['iconUrl']", "price['qualifier']")
    return f'''<div class="chips prices" {expr("if", source + " != null and !" + source + ".isEmpty()")}>
<span class="chip"{identity} {expr("each", "price : " + source)}>{prefix}{price}</span></div>'''


def inner(source, heading, details=(), title=None, var='entry', body='', layout=''):
    content = (f'<div class="heading">{artwork(var)}{h(f"{var}[{heading!r}]", 3)}</div>' if heading else '')
    content += compact_meta(var, details) + body
    header = f'<h3>{escape(title)}</h3>' if title else ''
    return (f'<section class="block" {expr("if", source + " != null and !" + source + ".isEmpty()")}>'
            + header + records(source, content, var, layout, 'subcard') + '</section>')


def artwork(row, size='', optional=False):
    attribute = ' data-nnm-optional-art' if optional else ''
    layers = f"{row}['imageLayers']"
    source = f"({row}['imageUrl'] ?: {row}['iconUrl'])"
    has_layers = f"{layers} != null and !{layers}.isEmpty()"
    wrapped_layers = (f'<span class="art layers {size}"{attribute} {expr("if", has_layers)}>'
                      f'<th:block {expr("each", "layer : " + layers)}>{img("layer", "layer-image")}</th:block></span>')
    one_image = (f'<span class="art {size}"{attribute} {expr("if", "!(" + has_layers + ") and " + source + " != null")}>'
                 f'{img(source, "item-image")}</span>')
    return f'<th:block {expr("if", row + " != null")}>{wrapped_layers}{one_image}</th:block>'


def compact_meta(row, details, labels=None, trailing=False, fixed_columns=False):
    chips = []
    for key, label in details:
        val = f"{row}['{key}']"
        display = f"#numbers.formatDecimal({val} * 100, 1, 1) + '%'" if key == 'probability' else val
        caption = labels.get(key, escape(label)) if labels else escape(label)
        field = f' data-field="{key}"' if fixed_columns else ''
        chips.append(f'<span{field} {expr("if", val + " != null and " + val + " != ''")}>'
                     f'<small>{caption}</small><strong {expr("text", display)}></strong></span>')
    style = 'inline-metadata world-row-end' if trailing else 'inline-metadata'
    return f'<div class="{style}">' + ''.join(chips) + '</div>' if chips else ''


def currency(row, amount, icon, label, identify=False):
    var = f"{row}['{amount}']"
    identity = ' data-currency="credits"' if identify and amount == 'credits' else ''
    return (f'<span class="chip"{identity} {expr("if", var + " != null")}>'
            + price_value(var + ' + ' + repr(' ' + label), var, f"{row}[{icon!r}]") + '</span>')


def item_tiles(source, title=None, details=(), currencies=(), label=None, confirmed=False, optional_art=False, limit=None):
    name = label or "(item['displayName'] ?: (item['item'] ?: (item['reward'] ?: (item['name'] ?: item['itemKey']))))"
    metadata = compact_meta('item', details)
    amounts = ''.join(currency('item', amount, icon, unit, identify=ducats in currencies)
                      for amount, icon, unit in currencies)
    if amounts:
        amounts = (f'<div class="chips prices" {expr("if", "item['prices'] == null or item['prices'].isEmpty()")}>'
                   + amounts + '</div>')
    current = p("'已确认'", 'chip', "item['confirmed'] == true") if confirmed else ''
    heading = h(name, 3, mark_raw_reference=True)
    tiles = records(source, f'<div class="heading">{artwork("item", optional=optional_art)}{heading}</div>' + metadata
                  + prices("item['prices']", identify=ducats in currencies) + amounts + current, 'item', 'tiles', 'tile', limit=limit)
    if limit:
        tiles += more_items(source, limit)
    if not title:
        return tiles
    return (f'<section class="block" {expr("if", source + " != null and !" + source + ".isEmpty()")}>'
            f'<h3>{title}</h3>{tiles}</section>')


def use_visual(key, present, fallback=''):
    exists = f"visual != null and visual['{key}'] != null and !visual['{key}'].isEmpty()"
    return (f'<th:block {expr("if", exists)}>{present}</th:block>'
            + (f'<th:block {expr("unless", exists)}>{fallback}</th:block>' if fallback else ''))


def add(code, title, body, scene='primary', subtitle=None, tag=None, style=None, subject_image=None, show_heading=True,
        usage_in_header=False, description=None, usage_in_body=False, hero_details=''):
    key = (code, scene)
    assert key not in SCENES
    accent = COMMAND_ACCENTS.get(code)
    content = card_content(code, scene, title, body, subtitle, tag, subject_image, show_heading, usage_in_header,
                           description, usage_in_body, hero_details)
    if key in RESULT_HINTS:
        style = (style or '') + """
.command-usage > div { display: flex; flex-wrap: wrap; align-items: baseline; gap: 2px 10px; min-width: 0; }
.command-usage > div > p { margin: 0; color: var(--primary); font-weight: 550; overflow-wrap: anywhere; }
"""
    art_key = command_art_key(code, scene) if 'data-nnm-template-art' in content else None
    SCENES[key] = CardScene(title, content, style or '', accent, art_key)


WORLD_COMMANDS_WITH_END_METADATA = {'alerts', 'cycles', 'invasions', 'sorties', 'archon-hunts', 'sentient-outposts',
                                    'daily-deals', 'global-upgrades', 'events', 'temporary-activities'}


def subject_summary(source, content):
    """单个主体在标题旁展示，多主体时各自跟随正文。"""
    single = f'{source} != null and {source}.size() == 1'
    hero = (f'<div class="world-summary" {expr("if", single)} {expr("with", f"row={source}[0]")}>'
            + content + '</div>')
    inline = f'<th:block {expr("unless", single)}>{content}</th:block>'
    return hero, inline


def world(code, title, heading, details=(), body='', layout='', summary=False, style=None,
          pending='pendingResolutions', limit=None):
    title_expr = f"row['{heading}']"
    heading_html = h(title_expr, mark_raw_reference=layout == 'sale-cards')
    header = f'<div class="heading">{artwork("visual", "headline")}{heading_html}</div>'
    resolution = inner(pending, 'fieldPath',
        [('reference','原值'), ('resolvedValue','已解析'), ('status','解析状态'), ('candidates','候选')],
        '待确认字段', layout='compact')
    visual = 'visual=visualItems != null and pos.index < visualItems.size() ? visualItems[pos.index] : null'
    trailing_fields = ({'level', 'expiry', 'remaining', 'completion', 'progress'}
                       if code in WORLD_COMMANDS_WITH_END_METADATA else set())
    left_details = [(key, label) for key, label in details if key not in trailing_fields]
    right_details = [(key, label) for key, label in details if key in trailing_fields]
    meta = (fields('row', details) if summary else compact_meta('row', left_details, fixed_columns=layout == 'sale-cards')
            + compact_meta('row', right_details, trailing=True))
    hero_details = ''
    row_details = header + meta
    if layout == 'bounty-board':
        row_details += p("'可能掉落'", 'drop-hint', "visual != null and visual['supplementalJobs'] != null"
            + " and !visual['supplementalJobs'].?[#this['candidateRewardPool'] != null and #this['candidateRewardPool'] != ''].isEmpty()")
    if body and layout != 'sale-cards' and code not in {'news', 'nightwave', 'construction-progress', 'global-upgrades'}:
        hero_details, row_details = subject_summary('items', row_details)
        first_visual = 'visual=visualItems != null and !visualItems.isEmpty() ? visualItems[0] : null'
        hero_details = f'<th:block {expr("with", first_visual)}>{hero_details}</th:block>'
        style = (style or '') + world_summary_style
    add(code, title, records('items', row_details + body, layout=layout,
        row_class='compact', bind=visual, limit=limit) + (more_items('items', limit) if limit else '') + notice()
        + p("'当前没有可用数据'", 'notice', "(items == null or items.isEmpty()) and notice == null") + resolution,
        style=style, hero_details=hero_details)


world_summary_style = """
.hero:has(.world-summary) { gap: 6px 18px; }
.world-summary { flex: 1 1 280px; min-width: 0; text-align: end; }
.world-summary .heading { justify-content: end; margin-bottom: 4px; }
.world-summary .inline-metadata:empty, main:has(.world-summary) > .record-list:has(> .record-row:only-child:empty) { display: none; }
.world-summary .inline-metadata > span { white-space: nowrap; }
.world-summary .art.headline { width: 32px; height: 32px; }
.world-summary h2 { font-size: 22px; }
.world-summary .inline-metadata { justify-content: end; gap: 3px 18px; font-size: 18px; font-variant-numeric: tabular-nums; }
.world-summary small { font-size: 15px; }
@media (max-width: 640px) {
  .world-summary { text-align: start; }
  .world-summary .heading, .world-summary .inline-metadata { justify-content: start; gap: 3px 12px; }
}
"""

expiry = [('expiry', '截止'), ('remaining', '剩余')]
mission = [('missionType','任务'), ('faction','阵营')]
quantity = [('count','数量')]
probability = quantity + [('probability','概率'), ('rarity','稀有度'), ('stage','阶段')]
credits = ('credits','creditsImageUrl','现金')
ducats = ('ducats','ducatsImageUrl','杜卡德')
aya = ('ayaPrice','ayaImageUrl','阿耶精华')
regal_aya = ('regalAyaPrice','regalAyaImageUrl','御品阿耶精华')

dense_header_style = """
main { padding: var(--page-inset); }
main > :not(:first-child) { margin-block-start: 8px; }
.hero { padding: 12px 16px; }
.hero h1 { font-size: 31px; }
"""
dense_diagnostics_style = """
main > .block .record-row { display: block; padding: 4px 6px; font-size: 14px; line-height: 1.25; }
main > .block :is(.heading, h3, .inline-metadata, .inline-metadata span) { display: inline; }
main > .block h3 { font-size: inherit; line-height: inherit; margin-inline-end: 4px; }
main > .block .inline-metadata span + span { margin-inline-start: 4px; }
main > .block .inline-metadata small { font-size: 13px; margin-inline-end: 3px; }
"""

usage_header_style = """
.hero-with-usage { display: grid; grid-template-columns: minmax(0, 1fr) minmax(220px, 2fr) auto; }
.hero-with-usage > .heading > div { min-width: 0; }
.hero-with-usage .command-usage { margin: 0; padding: 7px 9px; background: #f1f5fe; }
.hero-with-usage .command-usage p { font-size: 17px; font-weight: 500; margin: 0; }
@media (max-width: 630px) {
  .hero-with-usage { grid-template-columns: minmax(0, 1fr) auto; }
  .hero-with-usage .command-usage { grid-column: 1 / -1; grid-row: 2; }
}
"""

arbitration_cards = (
    '<header class="arbitration-task">' + h("row['node']", 3)
    + p("row['status']", 'chip arbitration-status', "!#strings.isEmpty(row['status'])") + '</header>'
    + '<div class="arbitration-meta">'
    + p("row['faction']", 'chip arbitration-faction') + p("row['missionType']", 'chip arbitration-mission')
    + f'<span class="chip arbitration-grade" {expr("if", "row['efficiencyGrade'] != null")} '
    + f'{expr("classappend", "'grade-' + row['efficiencyGrade']")} '
    + f'{expr("text", "row['efficiencyGrade'] + ' 级'")}></span>'
    + f'<span class="arbitration-essence" {expr("if", "row['essenceAmount'] != null")}>'
    + f'<strong {expr("text", "'约 ' + row['essenceAmount']")}></strong><small>精华/时</small></span></div>'
    + '<div class="arbitration-when">'
    + p("row['activation'] + ' – ' + row['expiry']", 'arbitration-time', "row['activation'] != null")
    + p("row['label']", 'muted') + p("row['countdown']", 'muted') + '</div>')
arbitration_style = usage_header_style + """
main { padding: var(--page-inset); }
main > :not(:first-child) { margin-block-start: 8px; }
.hero h1 { font-size: 31px; }
.arbitration-grid > .record-row { display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1.3fr) minmax(0, 1fr); gap: 5px 12px; }
.arbitration-task { display: flex; flex-wrap: wrap; align-items: baseline; gap: 4px; }
.arbitration-task h3 { font-size: 18px; }
.arbitration-status { background: var(--primary); color: white; }
.arbitration-grid > .record-row:has(.arbitration-status) { background: var(--tint); }
.arbitration-meta, .arbitration-when { display: flex; align-items: baseline; flex-wrap: wrap; gap: 3px 5px; }
.arbitration-meta .chip { font-size: 14px; line-height: 1.45; }
.arbitration-faction { background: #e6edfc; }
.arbitration-mission { background: #f0f2f6; color: var(--muted); }
.arbitration-grade { background: #f0ebf8; color: #5d4483; font-weight: 750; white-space: nowrap; }
.arbitration-grade.grade-A { background: #ddf4ea; color: #1f674b; }
.arbitration-grade.grade-B { background: #e3edfe; color: #285480; }
.arbitration-grade.grade-C { background: #faefd8; color: #7c5316; }
.arbitration-essence { display: flex; gap: 3px; align-items: baseline; margin-inline-start: auto;
  color: var(--on-primary); font-variant-numeric: tabular-nums; }
.arbitration-essence strong { font-size: 18px; }
.arbitration-essence small { font-size: 13px; white-space: nowrap; }
.arbitration-when p { font-size: 14px; }
.arbitration-when { justify-content: end; text-align: end; }
.arbitration-time { font-variant-numeric: tabular-nums; color: var(--muted); white-space: nowrap; }
.notice { font-size: 16px; padding: 7px 10px; }
@media (max-width: 620px) {
  .arbitration-grid > .record-row { grid-template-columns: minmax(0, 1fr) minmax(0, 1.3fr); }
  .arbitration-when { grid-column: 1 / -1; }
}
"""
arbitration_body = records('items', arbitration_cards, layout='arbitration-grid') + notice()
add('arbitration', '仲裁', arbitration_body, style=arbitration_style, usage_in_header=True)
add('efficient-arbitration', '高效仲裁', arbitration_body, style=arbitration_style,
    subtitle="'未来 C 级及以上 · 预测排期'", tag="items != null ? items.size() + ' 场' : null")
fissure_row = (
    f'<div class="fissure-line" {expr("classappend", "visual != null ? visual['tierKey'] : null")}>'
    + f'<div class="fissure-tier" {expr("title", "row['tier']")}>'
    + '<span class="fissure-era-art" aria-hidden="true">'
    + f'<span class="fissure-era-icon" data-nnm-optional-art {expr("if", "visual != null and visual['tierImageUrl'] != null")}>'
    + img("visual['tierImageUrl']", 'fissure-icon') + '</span>'
    + f'<span class="fissure-era-composite" data-nnm-optional-art '
    + f'{expr("if", "visual != null and visual['tierCompositeImageUrls'] != null")}>'
    + f'<th:block {expr("each", "relicIcon : visual['tierCompositeImageUrls']")}>'
    + img("relicIcon", 'fissure-icon') + '</th:block></span></span>'
    + f'<strong class="fissure-era-label" {expr("text", "row['tier']")}></strong></div>'
    + f'<h2 class="fissure-mission" {expr("text", "row['missionType']")}></h2>'
    + '<div class="fissure-location">'
    + '<div class="fissure-site">'
    + h("visual != null and visual['systemName'] != null and row['node'] == row['missionType']"
        + " ? visual['systemName'] : row['node']", 3)
    + p("visual['systemName']", 'fissure-system', "visual != null and visual['systemName'] != null"
        + " and row['node'] != row['missionType']"
        + " and (row['node'] == null or !#strings.contains(row['node'], visual['systemName']))") + '</div>'
    + p("'节点基础等级 ' + visual['nodeLevel']", 'fissure-node-level', "visual != null and visual['nodeLevel'] != null")
    + p("visual['faction'] ?: visual['baseFaction']", 'fissure-faction',
        "visual != null and (visual['faction'] != null or visual['baseFaction'] != null)") + '</div>'
    + f'<div class="fissure-time" {expr("classappend", "visual != null and visual['endingSoon'] == true ? 'ending-soon' : null")}>'
    + f'<strong {expr("text", "row['remaining'] ?: row['expiry']")}></strong></div></div>')
fissure_style = """
.hero p { font-size: 17px; }
/* 同组共享时间列，最长倒计时决定列宽。 */
.fissure-list { grid-template-columns: minmax(110px, .8fr) minmax(116px, 1.02fr) minmax(0, 2.2fr) max-content; }
.fissure-list > .record-row { display: grid; grid-column: 1 / -1; grid-template-columns: subgrid; padding: 0 !important; }
.fissure-list > .record-row + .record-row { border-block-start: 1px solid var(--line); }
.fissure-line { --era: #51647e; --fissure-icon-size: 42px; display: grid; align-items: center; min-height: 64px;
  grid-column: 1 / -1; grid-template-columns: subgrid;
  gap: 4px 13px; padding: 7px 12px; border-inline-start: 4px solid var(--era);
  background: color-mix(in srgb, var(--era) 8%, var(--card)); }
.fissure-line.VoidT1 { --era: #88684a; }
.fissure-line.VoidT2 { --era: #5f704e; }
.fissure-line.VoidT3 { --era: #627795; }
.fissure-line.VoidT4 { --era: #8c6b31; }
.fissure-line.VoidT5 { --era: #8e5169; }
.fissure-line.VoidT6 { --era: #216f9d; }
.fissure-tier { display: flex; align-items: center; gap: 7px; min-height: var(--fissure-icon-size); color: var(--era); }
.fissure-era-art { flex: 0 0 var(--fissure-icon-size); height: var(--fissure-icon-size); }
.fissure-era-icon, .fissure-icon { display: block; width: 100%; height: 100%; object-fit: contain; }
.fissure-era-composite { display: grid; grid-template: 1fr 1fr / 1fr 1fr; gap: 0;
  width: 100%; height: 100%; padding: 2px; border-radius: 10px; background: #e1eef5; }
.fissure-era-composite > img { min-width: 0; min-height: 0; }
.fissure-era-label { font-size: 25px; line-height: 1.12; font-weight: 780; white-space: nowrap; }
.fissure-mission { font-size: clamp(23px, 3vw, 29px) !important; font-weight: 750; line-height: 1.16; }
.fissure-location { min-width: 0; }
.fissure-site { display: flex; align-items: baseline; flex-wrap: wrap; gap: 0 7px; }
.fissure-location h3 { margin: 0; font-size: clamp(22px, 2.7vw, 27px) !important; min-width: 0; line-height: 1.17; }
.fissure-location p { margin: 0; font-size: 19px; color: var(--muted); }
.fissure-location :is(.fissure-faction, .fissure-node-level) { display: inline-block; font-size: 18px; line-height: 1.35; }
.fissure-node-level { margin-inline-end: 12px !important; }
.fissure-time { color: var(--on-primary); font-size: clamp(21px, 2.8vw, 28px); white-space: nowrap; text-align: end;
  font-variant-numeric: tabular-nums; }
.fissure-time strong { display: inline-block; padding: 3px 6px; border-radius: 8px; line-height: 1.2; }
.fissure-time.ending-soon strong { background: #fce9eb; color: #9c242e; }
@media (max-width: 650px) {
  .fissure-list { grid-template-columns: 94px minmax(0, 1fr) max-content; }
  .fissure-line { --fissure-icon-size: 32px;
    gap: 3px 8px; padding: 6px 8px; }
  .fissure-tier { grid-row: 1 / span 2; }
  .fissure-era-label { font-size: 21px; }
  .fissure-mission { grid-column: 2; font-size: 22px !important; }
  .fissure-location { grid-row: 2; grid-column: 2 / -1; }
  .fissure-time { grid-column: 3; grid-row: 1; font-size: clamp(16px, 4.2vw, 22px); }
  .fissure-location h3 { font-size: 21px !important; }
}
"""
for code, title, mode, related_modes in [
        ('fissures', '虚空裂隙', '普通', '另查「钢铁裂隙」「九重天裂隙」'),
        ('steel-fissures', '虚空裂隙', '钢铁路径', '另查「裂隙」「九重天裂隙」'),
        ('void-storms', '九重天裂隙', '虚空风暴', '另查「裂隙」「钢铁裂隙」')]:
    add(code, title, records('items', fissure_row, layout='fissure-list',
        bind='visual=visualItems != null and pos.index < visualItems.size() ? visualItems[pos.index] : null')
        + notice() + p("'当前没有裂隙任务'", 'notice', "(items == null or items.isEmpty()) and notice == null"),
        subtitle=repr(related_modes), tag=repr(mode), style=fissure_style)
for code, title in [('sorties','突击'), ('archon-hunts','执刑官猎杀')]:
    world(code, title, 'boss', expiry,
        inner("row['variants']", 'node', [('missionType','任务'), ('modifier','条件')], '阶段', layout='compact')
        + use_visual('possibleShardVariants', item_tiles("visual['possibleShardVariants']", '源力石候选')
            + p("visual['shardSelectionStatus']", 'muted')), 'wide')
world('alerts', '警报', 'node', [('mission','任务'), ('faction','阵营'), ('level','等级')] + expiry,
    use_visual('rewardItems', item_tiles("visual['rewardItems']", '奖励物品', quantity), p("row['reward']"))
    + f'<div class="chips" {expr("if", "visual != null")}>'
    + currency('visual', 'rewardCredits', 'creditsImageUrl', '现金') + '</div>')
world('cycles', '平原周期', 'name', [('state','状态')] + expiry, layout='compact')
world('daily-deals', '每日特惠', 'item', [('discount','折扣'), ('stock','库存'), ('sold','已购'), ('remaining','剩余')],
      prices("row['prices']"))
sale_item_resolutions = (
    f'<th:block {expr("if", "pendingResolutions != null")} {expr("with", "saleItemPath='items[' + pos.index + '].item'")}>'
    + f'<div class="sale-resolution" {expr("each", "issue : pendingResolutions.?[#this['fieldPath'] == #ctx.getVariable('saleItemPath')]")}>'
    + compact_meta('issue', [('status','物品解析'), ('resolvedValue','已解析'), ('candidates','候选')])
    + p("issue['reference']", 'muted', "issue['reference'] != null and issue['reference'] != row['item']")
    + '</div></th:block>')
# 物品诊断跟着对应商品展示；原始值已经是标题时只追加解析状态和可能的候选。
sale_other_resolutions = r"(pendingResolutions == null ? null : pendingResolutions.?[!#this['fieldPath'].matches('items\[[0-9]+\]\.item')])"
world('flash-sales', '限时促销', 'item', [('discount','折扣')] + expiry, prices("row['prices']") + sale_item_resolutions,
    layout='sale-cards', pending=sale_other_resolutions, limit=20, style=dense_header_style + dense_diagnostics_style + """
.sale-cards > .record-row { display: grid; grid-template-columns: minmax(0, 1fr) 80px 152px 182px minmax(132px, 18%);
  gap: 5px 16px; font-size: 17px; line-height: 1.25; font-variant-numeric: tabular-nums; }
.sale-cards .heading { display: grid; grid-template-columns: 32px minmax(0, 1fr); gap: 8px; }
.sale-cards .heading h2 { grid-column: 2; font-size: 19px; line-height: inherit; min-width: 0; }
.sale-cards:not(:has(.art)) .heading { grid-template-columns: 0 minmax(0, 1fr); gap: 0; }
.sale-cards .heading .raw-reference { font-size: 14px; line-height: 1.18; font-weight: 600; }
.sale-cards .art.headline { height: 32px; width: 32px; }
.sale-cards .inline-metadata { display: contents; }
.sale-cards [data-field] { grid-row: 1; gap: 6px; min-width: 0; }
.sale-cards [data-field=discount] { grid-column: 2; color: var(--primary); }
.sale-cards [data-field=expiry] { grid-column: 3; }
.sale-cards [data-field=remaining] { grid-column: 4; }
.sale-cards .inline-metadata small { font-size: 14px; flex: none; color: var(--muted); }
.sale-cards .prices { grid-column: 5; grid-row: 1; margin-block: 0; }
.sale-cards .chip { font-size: 16px; padding: 2px 5px; }
.sale-cards .price-with-icon > span { flex: none; white-space: nowrap; }
.sale-cards .price-with-icon { flex-wrap: wrap; justify-content: end; }
.sale-cards .sale-resolution { grid-column: 1 / -1; font-size: 15px; }
.sale-resolution .inline-metadata { display: flex; }
@media (max-width: 899px) {
  .sale-cards > .record-row { grid-template-columns: 80px minmax(132px, 1fr) minmax(160px, 1fr) minmax(160px, 25%); }
  .sale-cards .heading { grid-column: 1 / 4; }
  .sale-cards [data-field] { grid-row: 2; }
  .sale-cards [data-field=discount] { grid-column: 1; }
  .sale-cards [data-field=expiry] { grid-column: 2; }
  .sale-cards [data-field=remaining] { grid-column: 3; }
  .sale-cards .prices { grid-column: 4; grid-row: 1 / 3; }
}
@media (max-width: 680px) {
  .sale-cards > .record-row { grid-template-columns: minmax(0, 1fr) minmax(0, 1.15fr); column-gap: 9px; font-size: 15px; }
  .sale-cards .heading { grid-column: 1 / -1; }
  .sale-cards [data-field=expiry] { grid-column: 1; grid-row: 3; }
  .sale-cards [data-field=remaining] { grid-column: 2; grid-row: 3; }
  .sale-cards .prices { grid-column: 2; grid-row: 2; }
}
.sale-resolution { margin-block-start: 2px; color: var(--muted); }
""")

def invasion_side(key, title):
    lower = key + 'Rewards'
    return (f'<div class="block"><h3>{title}</h3>' + p(f"row['{key}Missions']", 'muted')
        + use_visual(lower, item_tiles(f"visual['{lower}']", details=quantity), p(f"row['{key}Reward']")) + '</div>')

invasion_progress = (f'<div class="invasion-progress" {expr("if", "row['completion'] != null")}>'
    + f'<progress max="100" aria-label="入侵进度" {expr("value", "row['completion']")}></progress>'
    + f'<strong {expr("text", "#numbers.formatDecimal(row['completion'], 1, 1) + '%'")}></strong></div>')
world('invasions', '入侵', 'node', [],
    invasion_progress + '<div class="grid pair invasion-sides">' + invasion_side('attacker','进攻方')
    + invasion_side('defender','防守方') + '</div>', 'invasion-cards',
    style=dense_header_style + dense_diagnostics_style + """
.invasion-cards > .record-row { display: grid; gap: 3px; padding: 5px; }
.invasion-cards .heading h2 { font-size: 19px; line-height: 1.25; }
.invasion-cards .art { width: 25px; height: 25px; }
.invasion-cards .inline-metadata { justify-content: start; }
.invasion-progress { display: flex; align-items: center; gap: 8px; font-size: 16px;
  color: var(--on-primary); font-variant-numeric: tabular-nums; }
.invasion-progress progress { flex: 1; min-width: 0; height: 8px; border: 0; appearance: none; }
.invasion-progress progress::-webkit-progress-bar { background: var(--tint); border: 1px solid var(--line); border-radius: 12px; }
.invasion-progress progress::-webkit-progress-value { background: linear-gradient(90deg, var(--command-accent), var(--command-highlight));
  border-radius: 12px; }
.invasion-progress progress::-moz-progress-bar { background: var(--command-accent); }
.invasion-progress strong { min-width: 5ch; text-align: end; }
.invasion-sides { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.invasion-sides .block > :not(:first-child) { margin-top: 3px; }
.invasion-sides .block > .muted { font-size: 15px; }
.invasion-sides .tiles { display: flex; flex-wrap: wrap; gap: 3px; padding: 0; background: transparent; }
.invasion-sides .tiles > .tile { padding: 2px 4px; gap: 2px 5px; border: 0; }
.invasion-sides .tile h3 { font-size: 17px; }
""")
steel_rewards_style = """
/* 内嵌列表与外层商品共用价格栏右边线。 */
.steel-rewards .tiles.record-list { padding-inline: 0 !important; }
.steel-rewards .tiles > .tile { display: grid; align-items: center; gap: 4px 8px;
  padding-inline: 0 !important; grid-template-columns: minmax(145px, 1fr) minmax(0, 1.4fr) auto; }
.steel-rewards > .record-row > .heading .art { width: 44px; height: 44px; }
.steel-rewards .tile .art { width: 34px; height: 34px; }
.steel-rewards .inline-metadata { font-variant-numeric: tabular-nums; }
.steel-rewards .tile .prices { margin-block: 0; }
@media (max-width: 660px) {
  .steel-rewards .tiles > .tile { grid-template-columns: minmax(0, 1fr) auto; }
  .steel-rewards .tile > .inline-metadata { grid-row: 2; grid-column: 1 / -1; }
  .steel-rewards .tile > .prices { grid-row: 1; grid-column: 2; }
}
"""
world('steel-path', '钢铁奖励', 'reward', [('status','状态'), ('expiry','截止'), ('nextAppearance','下次预计')],
    use_visual('prices', prices("visual['prices']"), p("row['price']", 'chip price-fallback', "!#strings.isEmpty(row['price'])"))
    + use_visual('rotation', item_tiles("visual['rotation']", '每周轮换',
        [('count','兑换数量'), ('nextAppearance','下次预计')])),
    layout='steel-rewards', style=steel_rewards_style)
world('nightwave', '电波', 'title', [('frequency','频次'), ('reputation','声望')], p("row['description']"))
world('news', '官方新闻', 'title', [('publishedAt','发布')], p("row['link']", 'link'), 'wide')

twitch_reward = ('<div class="heading">' + artwork('reward', optional=True)
    + '<div>' + h("reward['name']", 3) + p("reward['kind']", 'muted') + '</div></div>'
    + p("reward['condition']") + p("reward['window']", 'muted'))
twitch_hero, twitch_heading = subject_summary('campaigns', '<div class="heading">' + artwork('row', optional=True)
    + '<div>' + h("row['name']") + p("row['window']", 'muted') + '</div>'
    + p("row['status']", 'chip') + '</div>')
twitch_campaign = (twitch_heading + p("row['channels']", 'muted')
    + records("row['rewards']", twitch_reward, var='reward', layout='tiles', row_class='tile')
    + p("'奖励细目见 Twitch 活动页'", 'muted', "row['rewards'] == null or row['rewards'].isEmpty()"))
twitch_style = dense_header_style + world_summary_style + """
.world-summary .heading .art { width: 42px; height: 42px; }
.world-summary .heading .muted { font-size: 16px; }
.twitch-campaign { display: grid; align-content: start; gap: 6px; padding: 10px 12px; }
.twitch-campaign > .heading .art { width: 62px; height: 62px; }
.twitch-campaign > .heading .chip { margin-left: auto; }
.twitch-campaign .tile { padding: 6px 8px; }
.twitch-campaign .tile .art { width: 34px; height: 34px; }
"""
add('twitch-drops', 'Twitch 掉宝',
    records('campaigns', twitch_campaign, layout='twitch-campaigns', row_class='twitch-campaign')
    + notice()
    + '<p class="muted">游戏内奖励请先关联账号，达成条件后在 Twitch 掉宝库存领取。</p>',
    subtitle="refreshedAt != null ? '北京时间 · 更新 ' + refreshedAt : 'Warframe · 北京时间'",
    hero_details=twitch_hero, style=twitch_style)

world('construction-progress', '舰队建造', 'name', body=p("row['progress']", 'metric'))
world('sentient-outposts', '先遣舰', 'node', [('systemName','星系')] + mission + [('activation','开始')] + expiry,
      p("row['description']") + use_visual('rewards', item_tiles("visual['rewards']", '奖励', quantity)))
world('clan-initiative', '氏族周任务', 'week', [('region','区域')],
    use_visual('rewards', item_tiles("visual['rewards']", '氏族周奖励', quantity + [('points','积分'), ('claimed','领取状态')]),
        inner("row['rewards']", 'item', quantity + [('points','积分'), ('claimed','领取状态')], '氏族周奖励',
            layout='compact')), 'wide')

# 奖励组只接收服务端筛选后的当前物品，副行按需展示楼层与数量或元素。
weekly_calendar = (f'<section class="card weekly-group weekly-calendar" {expr("if", "!#lists.isEmpty(calendarDays)")}>'
    + '<h2>1999 日历<span class="muted">同日奖励任选一项</span></h2>'
    + '<div class="weekly-dates">'
    + f'<div class="weekly-day" {expr("each", "day : calendarDays")}>'
    + f'<time {expr("text", "day['title']")}></time><div class="weekly-choices">'
    + f'<div class="weekly-option" {expr("each", "gift : day['rewards']")}>'
    + img("gift['imageUrl']", 'weekly-art') + h("gift['name']", 3)
    + '</div></div></div></div></section>')

weekly_rewards = (f'<section class="card weekly-group" {expr("each", "section : groups")}>'
    + h("section['title']") + '<div class="weekly-grid">'
    + f'<div class="weekly-gift" {expr("each", "gift : section['rewards']")}>'
    + img("gift['imageUrl']", 'weekly-art')
    + '<div>' + h("gift['name']", 3)
    + p("gift['detail']", "muted", "!#strings.isEmpty(gift['detail'])")
    + '</div></div></div></section>'
    + weekly_calendar
    + p("'本期暂无已确认奖励'", "notice", "#lists.isEmpty(groups) and #lists.isEmpty(calendarDays)"))

add('weekly-rewards', 'Tenno大学习', weekly_rewards, style=dense_header_style + """
.weekly-group { padding: 10px 14px; }
.weekly-group h2 { font-size: 21px; color: var(--primary); margin-bottom: 7px; }
.weekly-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 6px; }
.weekly-gift { display: flex; align-items: center; gap: 8px; background: var(--tint);
    min-height: 56px; border-radius: 8px; padding: 6px 9px; overflow-wrap: anywhere; }
.weekly-gift h3 { font-size: 17px; line-height: 1.3; margin: 0; }
.weekly-gift .muted { font-size: 14px; margin: 2px 0 0; }
.weekly-calendar h2 .muted { font-size: 15px; font-weight: 500; margin-left: 12px; }
.weekly-dates { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px; }
.weekly-day { display: flex; align-items: center; background: var(--tint); border-radius: 8px; padding: 7px 9px; }
.weekly-day time { flex: none; font-size: 16px; font-weight: 700; color: var(--primary); font-variant-numeric: tabular-nums; }
.weekly-choices { display: grid; grid-auto-flow: column; grid-auto-columns: minmax(0, 1fr); flex: 1; min-width: 0; }
.weekly-option { display: flex; align-items: center; gap: 5px; margin-left: 8px; padding-left: 8px; border-left: 1px solid var(--line); }
.weekly-option h3 { font-size: 16px; margin: 0; overflow-wrap: anywhere; line-height: 1.35; }
.weekly-option .weekly-art { width: 36px; height: 36px; }
@media (max-width: 800px) { .weekly-dates { grid-template-columns: minmax(0, 1fr); } }
.weekly-art { flex: none; width: 44px; height: 44px; object-fit: contain; }
@media (max-width: 700px) { .weekly-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
""")


def circuit_route(incarnon, upcoming):
    """同一周内分开筛选两条路线，各自标注时间窗和预计来源。"""
    label = '灵化武器' if incarnon else '战甲'
    kind = 'weapons' if incarnon else 'frames'
    flags = f"#this['incarnon'] == {str(incarnon).lower()} and #this['next'] == {str(upcoming).lower()}"
    rewards = f"rewards=visualItems == null ? null : visualItems.?[{flags}]"
    present = 'rewards != null and !rewards.isEmpty()'
    date = "rewards[0]['activation']" if upcoming else "rewards[0]['expiry']"
    timing = p(("'开始 '" if upcoming else "'截止 '") + ' + ' + date, 'muted',
               present + ' and !#strings.isEmpty(' + date + ')')
    estimate = p("'预计'", 'chip', present + " and rewards[0]['estimated'] == true") if upcoming else ''
    empty = '下周尚未确认' if upcoming else '本周暂无数据'
    return (f'<div class="circuit-route {kind}" {expr("with", rewards)}>'
            + f'<div class="route-heading"><h3>{label}</h3>{estimate}{timing}</div>'
            + item_tiles('rewards', optional_art=True)
            + p(repr(empty), 'muted', 'rewards == null or rewards.isEmpty()') + '</div>')


def circuit_period(upcoming):
    """先看本周，再看下周，同一时间段内先战甲后灵化武器。"""
    title = '下周预览' if upcoming else '本周可选'
    return (f'<section class="card circuit-period"><h2>{title}</h2>'
            + circuit_route(False, upcoming) + circuit_route(True, upcoming) + '</section>')


circuit_style = dense_header_style + """
.circuit-period { padding: 10px 14px; }
.circuit-period h2 { font-size: 22px; color: var(--primary); }
.circuit-route { margin-top: 6px; }
.circuit-route + .circuit-route { padding-top: 7px; border-top: 1px solid var(--line); }
.route-heading { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 9px; margin-bottom: 5px; }
.route-heading .chip { font-size: 15px; padding-block: 0; }
.route-heading .muted { margin-inline-start: auto; font-size: 16px; }
.circuit-route .tiles { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 6px;
  box-shadow: none; border: 0; padding: 0; background: transparent; }
.circuit-route.weapons .tiles { grid-template-columns: repeat(5, minmax(0, 1fr)); }
.circuit-route .tiles .tile { padding: 5px 7px; border: 0; }
.circuit-route .tile .heading { flex-wrap: nowrap; width: 100%; align-items: center; gap: 6px; }
.circuit-route .tile h3 { font-size: 18px; min-width: 0; overflow-wrap: anywhere; }
.circuit-route .tile .art { width: 42px; height: 42px; }
@media (max-width: 739px) {
  .circuit-route.weapons .tiles { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .circuit-route .tile .heading { flex-direction: column; text-align: center; }
  .circuit-route .tile h3 { font-size: 16px; }
}
"""
add('circuit', '回廊轮换', circuit_period(False) + circuit_period(True) + notice()
    + inner('pendingResolutions', 'fieldPath',
        [('reference', '原值'), ('resolvedValue', '已解析'), ('status', '解析状态'), ('candidates', '候选')],
        '待确认字段', layout='compact')
    + '<footer class="command-usage"><strong>用法</strong><p>发送「回廊」或「钢铁回廊」查看两条路线</p></footer>',
    subtitle="'普通回廊选一套战甲，钢铁回廊选两件灵化适配器（第 5、10 阶）'",
    style=circuit_style, usage_in_body=True)

calendar_raw = "visual != null and ((visual['challenges'] != null and !visual['challenges'].isEmpty()) or (visual['rewards'] != null and !visual['rewards'].isEmpty()))"
calendar_date = ("row['date'] != null and #strings.startsWith(row['date'], '1999-')"
    " ? #strings.substring(row['date'], 5) : row['date']")
calendar_challenges = (f'<div class="calendar-task" {expr("each", "challenge : visual['challenges']")}>'
    + f'<strong {expr("text", "challenge['title']")}></strong>'
    + p("challenge['description']") + '</div>')
calendar_items = (f'<div class="calendar-rewards" '
    + expr('if', "visual['rewards'] != null and !visual['rewards'].isEmpty()")
    + '><span class="calendar-reward-label">可选奖励</span><div class="calendar-options">'
    + f'<span class="calendar-reward" {expr("each", "reward : visual['rewards']")}>'
    + artwork('reward', optional=True)
    + f'<strong {expr("text", "reward['displayName'] ?: (reward['item'] ?: reward['itemKey'])")}></strong>'
    + '</span></div></div>')
calendar_content = (f'<time {expr("text", calendar_date)}></time><div class="calendar-events">'
    + f'<th:block {expr("if", calendar_raw)}>{calendar_challenges}{calendar_items}</th:block>'
    + f'<th:block {expr("unless", calendar_raw)}>'
    + inner("row['events']", 'challenge', [('description','条件'), ('reward','奖励')], layout='compact')
    + '</th:block></div>')
add('calendar-1999', '1999 日历', records('items', calendar_content, layout='calendar-days',
    bind='visual=visualItems != null and pos.index < visualItems.size() ? visualItems[pos.index] : null')
    + notice() + p("'当前没有可用数据'", 'notice', '(items == null or items.isEmpty()) and notice == null')
    + inner('pendingResolutions', 'fieldPath',
        [('reference','原值'), ('resolvedValue','已解析'), ('status','解析状态'), ('candidates','候选')],
        '待确认字段', layout='compact'), style=dense_header_style + dense_diagnostics_style + """
.calendar-days.record-list { padding: 1px 10px; grid-template-columns: minmax(70px, max-content) minmax(0, 1fr); column-gap: 18px; }
.calendar-days.record-list > .record-row { display: grid; grid-column: 1 / -1; grid-template-columns: subgrid;
  align-items: center; padding: 6px 3px; }
.calendar-days time { font-size: 21px; font-weight: 750; color: var(--on-primary); font-variant-numeric: tabular-nums; }
.calendar-events { display: grid; gap: 5px; min-width: 0; }
.calendar-task, .calendar-rewards { display: grid; grid-template-columns: 8.5em minmax(0, 1fr); align-items: center;
  font-size: 19px; gap: 5px 18px; }
.calendar-task strong, .calendar-reward strong { font-size: 19px; line-height: 1.25; }
.calendar-task p { margin: 0; font-size: 18px; color: var(--muted); }
.calendar-reward-label { font-size: 17px; color: var(--muted); }
.calendar-options { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); align-items: center; gap: 5px 12px; }
.calendar-reward { display: flex; gap: 7px; max-width: 100%; align-items: center; justify-self: start;
  padding: 2px 7px; background: var(--tint); border-radius: 6px; }
.calendar-reward:only-child { grid-column: 1 / -1; }
@media (min-width: 1260px) {
  .calendar-events:has(> .calendar-task + .calendar-rewards) { grid-template-columns: 1.2fr 1fr; column-gap: 18px; }
  .calendar-task, .calendar-rewards { grid-template-columns: 9em minmax(0, 1fr); }
  .calendar-events:has(.calendar-task) .calendar-rewards { grid-template-columns: 4em minmax(0, 1fr); }
}
.calendar-days .art { width: 30px; height: 30px; flex: none; }
@media (max-width: 800px) {
  .calendar-options { grid-template-columns: minmax(0, 1fr); }
  .calendar-task, .calendar-rewards { grid-template-columns: 6em minmax(0, 1fr); }
}
@media (max-width: 560px) {
  .calendar-task, .calendar-rewards { grid-template-columns: minmax(0, 1fr); }
  .calendar-days.record-list > .record-row { align-items: start; }
}
""")

inventory_style = dense_header_style + dense_diagnostics_style + """
.inventory-cards > .record-row { display: grid; gap: 6px; padding: 8px; }
.inventory-cards .inline-metadata { justify-content: start; }
.inventory-cards :is(.tile, .subcard) { padding: 4px 5px; gap: 4px 8px; }
.inventory-cards .tile h3 { font-size: 16px; line-height: 1.22; min-width: 0; }
.inventory-cards .tile .heading { gap: 4px; }
.inventory-cards .tile .heading .raw-reference { font-size: 14px; line-height: 1.2; font-weight: 600; }
.inventory-cards .art { width: 26px; height: 26px; }
.inventory-cards .tile .prices { margin-top: 0; gap: 3px; }
.inventory-cards .chip { font-size: 14px; padding: 1px 4px; }
.inventory-cards .currency-icon { width: 17px; height: 17px; }
.inventory-cards ~ .block .record-row { padding: 3px 5px; font-size: 13px; line-height: 1.2; }
.inventory-cards ~ .block .inline-metadata small { margin-inline-end: 2px; }
"""

trader_style = dense_header_style + dense_diagnostics_style + """
.inventory-cards > .record-row { display: grid; grid-template-columns: minmax(0, 1fr); gap: 6px; padding: 6px; }
.inventory-cards:not(:has(.tile, .heading)) { display: none; }
.inventory-cards .inline-metadata { justify-content: start; }
.inventory-cards .tiles { column-gap: 24px; }
.inventory-cards .tile { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 4px 12px; align-items: center; }
.inventory-cards .tile h3 { font-size: 19px; line-height: 1.24; min-width: 0; grid-column: 2; }
.inventory-cards .tile .heading { display: grid; grid-template-columns: 38px minmax(0, 1fr); gap: 8px; }
.inventory-cards .tile .heading .raw-reference { font-size: 15px; font-weight: 600; }
.inventory-cards .art { width: 38px; height: 38px; }
.inventory-cards .tile .prices { margin-top: 0; gap: 4px 10px; max-width: 11em; }
.inventory-cards .chip { font-size: 17px; padding: 0; background: transparent; white-space: nowrap; }
.inventory-cards .prices:has(.chip + .chip) .chip:last-child { min-width: 3.6em; }
@media (min-width: 481px) {
  .inventory-cards .tiles:has(.prices > .chip + .chip) [data-currency=credits]:only-child {
    margin-inline-end: calc(3.6em + 10px);
  }
}
.inventory-cards .price-art .currency-icon { width: 21px; height: 21px; }
.inventory-cards ~ .block .record-row { padding: 3px 5px; font-size: 13px; line-height: 1.2; }
@media (min-width: 820px) {
  .inventory-cards .tiles:has(> :nth-child(3)) { grid-template-columns: repeat(2, minmax(0, 1fr));
    background: var(--tint) linear-gradient(var(--line), var(--line)) center / 1px 100% no-repeat; }
  .inventory-cards .tiles > .tile:nth-child(2) { border-top: 0; }
}
@media (max-width: 480px) {
  .inventory-cards .tile .prices { display: grid; gap: 2px; }
}
"""
for code, title, metadata, currencies in [
        ('void-trader','奸商',[('status','状态'), ('activation','到达'), ('expiry','离开')], (credits, ducats)),
        ('vault-trader','宝库商人',[('activation','到达'), ('expiry','离开')], (aya, regal_aya))]:
    inventory = "visual != null and visual['inventory'] != null and !visual['inventory'].isEmpty() ? visual['inventory'] : row['inventory']"
    world(code, title, 'location', metadata,
        f'<th:block {expr("with", "goods=" + inventory)}>' + item_tiles('goods', currencies=currencies,
            optional_art=code == 'vault-trader') + '</th:block>', layout='inventory-cards', style=trader_style)

research_mission_facts = [('faction', '阵营'), ('deviation', '偏差')]
research_mission_notes = (
    p("entry['missionTypeDescription'] ?: entry['description']", 'research-note muted',
        "(entry['missionTypeDescription'] ?: entry['description']) != null "
        "and (entry['missionTypeDescription'] ?: entry['description']) != entry['deviationDescription']")
    + p("entry['deviationDescription']", 'research-note muted'))
research_risks = (
    f'<section class="block research-risks" {expr("if", "entry['riskDetails'] != null and !entry['riskDetails'].isEmpty()")}> '
    + '<h3>风险条件</h3><ul>'
    + f'<li {expr("each", "risk : entry['riskDetails']")}>'
    + f'<strong {expr("text", "risk['name']")}></strong> '
    + f'<span class="muted" {expr("if", "risk['description'] != null")} '
    + f'{expr("text", "risk['description']")}></span></li></ul></section>'
    + f'<th:block {expr("if", "entry['riskDetails'] == null or entry['riskDetails'].isEmpty()")}> '
    + list_text('risk', "entry['risks']") + '</th:block>')
research_style = """
.research-note { flex-basis: 100%; }
.research-risks { padding-top: 5px; border-top: 1px solid var(--line); }
.research-risks > ul { margin-top: 4px; }
"""
for code, title in [('deep-archimedeas','深层科研'), ('hex-archimedeas','时光科研')]:
    world(code, title, 'type', expiry,
          p("(visual == null ? null : visual['typeDescription']) ?: row['description']", 'research-note muted',
              "(visual != null and visual['typeDescription'] != null) or row['description'] != null")
          + use_visual('personalModifierDetails', inner("visual['personalModifierDetails']", 'name',
              title='个人限制条件', body=p("entry['description']", 'research-note muted'), layout='research-modifiers'),
              list_text('modifier', "row['personalModifiers']"))
          + use_visual('missions', inner("visual['missions']", 'missionType', research_mission_facts, '任务',
              body=research_mission_notes + research_risks, layout='pair research-missions'),
              inner("row['missions']", 'missionType', research_mission_facts, '任务',
                  body=research_mission_notes + list_text('risk', "entry['risks']"), layout='pair research-missions'))
          + use_visual('rewards', item_tiles("visual['rewards']", '奖励', quantity)), 'wide', style=research_style)

def confirmed_descent_reward(field, difficulty):
    """读取命令投影已筛选的奖励对象，保留图标与实际数量。"""
    group = f"floor['{field}']"
    return (f'<div class="descent-rewards" {expr("if", group + " != null")}>'
        + f'<small>{difficulty}</small>'
        + f'<div class="descent-reward" {expr("each", "reward : " + group + "['options']")}>'
        + artwork("reward", optional=True)
        + p("'社区上报'", "chip", "reward['reported'] == true")
        + f'<span {expr("text", "reward['displayName'] ?: reward['name']")}></span>'
        + f'<span {expr("if", "reward['count'] != null and reward['count'].toString() != '1'")} '
        + f'{expr("text", "'× ' + reward['count']")}></span></div></div>')


descent = records("visual['challenges']", h("'第 ' + floor['index'] + ' 层'", 3)
    + p("floor['challenge']")
    + compact_meta('floor', [('type','模式')])
    + confirmed_descent_reward('normalReward', '普通')
    + confirmed_descent_reward('steelPathReward', '钢铁之路'),
    'floor', 'descent-floors', 'subcard')
descent_text = records("row['floors']", h("'第 ' + floor['floor'] + ' 层'", 3)
    + p("floor['challenge']") + compact_meta('floor', [('normalReward','普通'), ('steelPathReward','钢铁之路')]),
    'floor', 'descent-floors', 'subcard')
world('descents', '沉沦之地', 'expiry', (), use_visual('challenges', descent, descent_text), style=dense_diagnostics_style + """
.descent-floors > .record-row { display: flex; flex-wrap: wrap; align-items: baseline; gap: 4px 8px; padding: 6px; }
.descent-floors .inline-metadata { flex: 0 1 auto; }
.descent-rewards { display: flex; flex-wrap: wrap; gap: 4px; align-items: baseline; }
.descent-reward { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.descent-reward .art { width: 25px; height: 25px; }
""")
world('events', '活动目标', 'title', [('node','节点'), ('progress','进度'), ('goal','目标')] + expiry,
      p("row['description']") + use_visual('rewards', item_tiles("visual['rewards']", '奖励', quantity),
          inner("row['rewards']", 'item', quantity, '奖励', layout='compact')), 'wide')
world('global-upgrades', '全局增益', 'title', [('description','类型')] + expiry, p("row['value']", 'metric'))
world('in-game-market', '商城分类', 'title',
    body=use_visual('inventory', item_tiles("visual['inventory']", currencies=(credits,), optional_art=True, limit=16),
        list_text('product', "row['inventory']")), layout='inventory-cards', style=inventory_style)
world('temporary-activities', '社区活动与寻呼机', 'title',
      [('item','物品'), ('current','进度'), ('goal','目标'), ('publishedAt','发布时间')],
      p("row['description']") + use_visual('countedItems', item_tiles("visual['countedItems']", '目标物品', quantity)), 'wide')

def section(title, body, condition=None):
    visible = ' ' + expr('if', condition) if condition else ''
    return f'<section class="block"{visible}><h2>{title}</h2>{body}</section>'


def bounty_reward_grid(source):
    """展示本轮或候选奖池的物品名称和图标。"""
    label = "reward['displayName'] ?: reward['itemKey']"
    visible = source + " != null and !" + source + ".isEmpty()"
    return (f'<ul class="bounty-reward-grid" {expr("if", visible)}>'
        + f'<li {expr("each", "reward : " + source)}>{artwork("reward", optional=True)}'
        + h(label, 3, mark_raw_reference=True) + '</li></ul>')


def bounty_reward_line(source):
    """奖池独占一行，物品在行内按空间自动折行。"""
    visible = source + " != null and !" + source + ".isEmpty()"
    return (f'<div class="bounty-rewards" {expr("if", visible)}>'
        + bounty_reward_grid(source) + '</div>')


def bounty_level(row):
    """把最低和最高敌人等级合并成一个末列标签。"""
    low, high, fallback = (f"{row}[{field!r}]" for field in ('minEnemyLevel', 'maxEnemyLevel', 'level'))
    level = f"{low} != null and {high} != null and {low} != {high} ? {low} + '–' + {high} : ({low} ?: ({high} ?: {fallback}))"
    return (f'<span class="bounty-level" {expr("with", f"level={level}")}>'
        + f'<span {expr("if", "level != null")} {expr("text", "'等级 ' + level")}></span></span>')


def bounty_job_block(row, show_current_pool):
    reward_summary = f"{row}['rewardSummary']"
    pool = bounty_reward_line(reward_summary)
    if show_current_pool:
        pool += (p(f"{row}['rotationOnly'] == true ? '本轮无专属掉落' : '暂无掉落资料'", 'muted',
            f"{row}['rewardNotice'] == null and ({reward_summary} == null or {reward_summary}.isEmpty())")
            + p(f"{row}['rewardNotice']", 'muted'))
    return ('<header class="bounty-job-heading">' + h(f"{row}['type']", 3) + compact_meta(row,
        [('locationTag','地点'), ('minMR','段位')]) + bounty_level(row) + '</header>' + pool)


bounty_style = dense_diagnostics_style + """
main { padding: var(--page-inset); }
main > :not(:first-child) { margin-block-start: 8px; }
.hero { padding: 10px 14px; }
.hero h1 { font-size: 34px; }
.card.compact { padding: 8px 10px; }
.bounty-board > .record-row > .inline-metadata { flex: 1 1 auto; justify-content: end; }
.bounty-jobs > .record-row { display: grid; grid-template-columns: minmax(0, 1fr); padding: 6px 8px; gap: 4px; }
.bounty-jobs .block, .bounty-jobs .inline-metadata, .bounty-jobs p { margin-block: 0; }
.bounty-jobs .block > h2 { font-size: 20px; margin: 0 0 3px; }
.bounty-jobs p { font-size: 18px; line-height: 1.26; }
.bounty-job-heading { display: flex; flex-wrap: wrap; align-items: baseline; gap: 2px 9px; }
.bounty-job-heading h3 { font-size: 22px; line-height: 1.22; }
.bounty-job-heading .inline-metadata { gap: 2px 6px; line-height: 1.3; }
.bounty-job-heading .inline-metadata:not(:has(> *)) { display: none; }
.bounty-level { margin-inline-start: auto; text-align: end; white-space: nowrap; }
.bounty-level > span { display: inline-block; padding: 2px 7px; border-radius: 6px;
  color: var(--on-primary); background: var(--tint); font-size: 18px; font-weight: 680; font-variant-numeric: tabular-nums; }
.bounty-rewards { display: flex; flex-wrap: wrap; align-items: center; gap: 3px 8px; padding: 3px 5px;
  border-inline-start: 2px solid var(--line); }
.bounty-rewards > .bounty-reward-grid { flex: 1 1 300px; }
.bounty-reward-grid { display: flex; flex-wrap: wrap; align-items: center;
  gap: 3px 5px; list-style: none; padding: 0; margin: 0; }
.bounty-reward-grid > li { display: flex; align-items: center; gap: 5px; min-height: 30px;
  max-width: 100%; margin: 0; padding: 3px 5px; background: var(--card); border-radius: 7px; }
.bounty-reward-grid .art { width: 32px; height: 32px; border-radius: 5px; }
.bounty-reward-grid h3 { min-width: 0; font-size: 20px; line-height: 1.2; overflow-wrap: anywhere; }
/* 长奖池的紧凑尺寸跨主题一致，保留完整名称和字段诊断。 */
.bounty-reward-grid:has(> li:nth-child(12)) {
  display: grid; grid-template-columns: repeat(auto-fit, minmax(min(176px, 100%), 1fr));
  gap: 3px 5px !important; align-items: stretch;
}
.bounty-reward-grid:has(> li:nth-child(12)) > li {
  display: block; min-height: 29px !important; padding: 1px 5px !important; border: 0 !important;
  font-size: 16px; line-height: 1.13;
}
.bounty-reward-grid:has(> li:nth-child(12)) .art {
  width: 18px; height: 18px; vertical-align: middle; margin-inline-end: 4px;
}
.bounty-reward-grid:has(> li:nth-child(12)) h3 {
  display: inline; font-size: 16px !important; line-height: 1.13 !important;
}
.bounty-rewards:has(.bounty-reward-grid > li:nth-child(12)) { padding-block: 1px; }
.bounty-jobs > .record-row:has(.bounty-reward-grid > li:nth-child(12)) { gap: 3px !important; padding-block: 4px !important; }
main:has(.bounty-reward-grid > li:nth-child(12)) > .block .record-row {
  display: block !important; padding-block: 1px !important; font-size: 14px; line-height: 1.15;
}
main:has(.bounty-reward-grid > li:nth-child(12)) > .block :is(.heading, h3, .inline-metadata, .inline-metadata span) {
  display: inline !important; font-size: 14px !important; line-height: inherit;
}
.bounty-task-line { display: flex; align-items: baseline; flex-wrap: wrap; gap: 2px 9px; }
.bounty-task-line strong { font-size: 22px; line-height: 1.25; color: var(--on-primary); }
.bounty-task-line .bounty-condition { flex: 1 1 auto; font-size: 19px; color: var(--text); }
.bounty-task-line small { font-size: 16px; color: var(--muted); }
.bounty-task-line .art { width: 24px; height: 24px; }
.bounty-reward-grid .raw-reference { font-size: 14px; }
.cetus-camp-grid > .record-row { gap: 3px 8px; padding: 5px 7px; }
.cetus-camp-grid .record-row > h3 { flex: 0 1 120px; }
.cetus-camp-grid .record-row > ul { flex: 1 1 220px; }
.cetus-camp-grid ul { display: flex; flex-wrap: wrap; gap: 4px 8px; list-style: none; padding: 0; margin: 0; }
.cetus-camp-grid li { display: flex; align-items: center; margin: 0; padding: 2px 6px; background: var(--tint);
  border-radius: 6px; font-size: 17px; line-height: 1.25; }
"""
support_pool = "job['candidateRewardPool']"
support_rewards = f"{support_pool}['rewards']"
support_type = "job['missionType'] ?: (job['missionTypeKey'] ?: job['nodeName'])"
support_heading = ('<div class="bounty-task-line">' + artwork('job', optional=True)
    + f'<strong {expr("text", support_type)}></strong>'
    + f'<small {expr("if", "job['nodeName'] != null and job['nodeName'] != (" + support_type + ")")} '
    + f'{expr("text", "job['nodeName']")}></small>'
    + p("job['challengeDescription'] ?: (job['challengeName'] ?: job['challenge'])", 'bounty-condition'))
support_drop_line = (f'<th:block {expr("if", f"{support_pool} != null and {support_pool} != ''")}>'
    + bounty_reward_line(support_rewards) + '</th:block>')
pool_body = ('<div class="bounty-job-heading">' + h("pool['name']", 3) + bounty_level('pool')
    + '</div>' + bounty_reward_grid("pool['rewards']"))


def holdfast_level(field, label):
    """只有对应难度的区间完整时才显示等级。"""
    value = f"job[{field!r}]"
    low, high = "difficulty['minEnemyLevel']", "difficulty['maxEnemyLevel']"
    level = f"{low} != {high} ? {low} + '–' + {high} : {low}"
    return (f'<th:block {expr("if", f"{value} != null and {value} != ''")} {expr("with", "difficulty=" + value)}>'
        + f'<span {expr("if", f"!#strings.isEmpty({low}) and !#strings.isEmpty({high})")} '
        + f'{expr("text", f"{label!r} + ' ' + ({level}) + ' 级'")}></span></th:block>')


def supplemental_bounties():
    """在任务末列展示敌人等级，原有候选掉落保留独立行。"""
    levels = ('<div class="bounty-level">' + holdfast_level('normal', '普通')
              + holdfast_level('steelPath', '钢铁') + '</div>'
              + f'<th:block {expr("if", "job['normal'] == null and job['steelPath'] == null")}>'
              + bounty_level('job') + '</th:block>')
    details = [('node', '节点'), ('challenge', '条件'), ('normalLevel', '普通等级'), ('steelPathLevel', '钢铁等级')]
    body = support_heading + levels + '</div>' + support_drop_line
    return use_visual('supplementalJobs', records("visual['supplementalJobs']", body, 'job', 'bounty-jobs', 'subcard'),
        inner("row['supplementalJobs']", 'missionType', details, '独立赏金'))


holdfast_level_style = """
.hero .drop-hint, .bounty-board .drop-hint { color: var(--muted); font-size: 15px; margin: 2px 0 0; }
.bounty-task-line > .bounty-level { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 3px 5px; }
.bounty-task-line > .bounty-level:empty { display: none; }
"""
bounty_pools = use_visual('staticRewardPools',
    section('地区候选掉落', records("visual['staticRewardPools']", pool_body, 'pool', 'bounty-jobs', 'subcard')),
    inner("row['staticRewardPools']", 'name', title='候选掉落', body=list_text('reward', "entry['rewards']")))
cetus_camps = use_visual('campBounties',
    records("visual['campBounties']", h("camp['label']", 3) + list_text('mission', "camp['missions']"),
        'camp', 'cetus-camp-grid', 'subcard'))
for code, title in [('ostrons','希图斯赏金'), ('solaris','索拉里斯赏金'), ('entrati','英择谛赏金'), ('cavia','科维兽赏金'),
                    ('holdfasts','扎里曼赏金'), ('hex-bounties','1999 赏金'), ('syndicate-missions','集团任务')]:
    show_current_pool = code in {'ostrons', 'solaris', 'entrati'}
    bounty_job = use_visual('jobs',
        records("visual['jobs']", bounty_job_block('job', show_current_pool), 'job', 'bounty-jobs', 'subcard'))
    candidate_pools = (p("'另有 ' + visual['staticRewardPools'].size() + ' 组地区候选掉落。'", 'muted',
        "visual != null and visual['staticRewardPools'] != null and !visual['staticRewardPools'].isEmpty()")
        if show_current_pool else supplemental_bounties() + bounty_pools + p("row['supplementNotice']", 'muted',
            "row['supplementNotice'] != null and (visual == null or visual['supplementalJobs'] == null or visual['supplementalJobs'].isEmpty())"))
    world(code, title, 'syndicate', expiry,
          use_visual('missions', inner("visual['missions']", 'node', [('systemName','星球'), ('baseMissionType','任务'), ('nodeLevel','节点基础等级')],
              '任务节点', layout='compact'), list_text('node', "row['nodes']"))
          + bounty_job + candidate_pools
          + (cetus_camps if code == 'ostrons' else ''), 'bounty-board',
          style=bounty_style + holdfast_level_style)

fornax_live = "visual != null and visual['siteBounties'] != null and !visual['siteBounties'].isEmpty()"
fornax_rotation = p("row['supplementNotice']", 'fornax-status',
    f"!({fornax_live}) and row['supplementNotice'] != null")
fornax_job = ('<div class="bounty-job-heading">' + h("job['type']", 3, mark_raw_reference=True)
    + bounty_level('job') + '</div>' + p("job['description']")
    + bounty_reward_line("job['rewardSummary']") + p("job['rewardNotice']", 'muted'))
fornax_current = use_visual('jobs', section('本轮任务', records("visual['jobs']", fornax_job, 'job', 'fornax-jobs')))


def fornax_site_rewards(pool):
    """列出同据点特有物品，共有物品放在单独区块。"""
    blueprints, rewards = f"{pool}['blueprints']", f"{pool}['rewards']"
    visible = f"{pool} != null and (!{blueprints}.isEmpty() or !{rewards}.isEmpty())"
    return (f'<div class="bounty-rewards fornax-site-rewards" {expr("if", visible)}><strong>据点候选掉落</strong>'
        + '<div class="fornax-reward-lists">'
        + bounty_reward_grid(blueprints) + bounty_reward_grid(rewards) + '</div></div>')


fornax_site = h("site['name']", 3) + fornax_site_rewards('site')
fornax_sites = use_visual('fornaxSites', section('各据点候选掉落',
    records("visual['fornaxSites']", fornax_site, 'site', 'fornax-sites')))
fornax_shared = use_visual('fornaxSharedRewards', '<section class="block fornax-shared"><h2>各据点共有候选</h2>'
    + bounty_reward_grid("visual['fornaxSharedRewards']") + '</section>')
fornax_other = use_visual('staticRewardPools', section('按官方标题列出的候选掉落',
    records("visual['staticRewardPools']", pool_body, 'pool', 'fornax-sites')))


def fornax_difficulty(field, label):
    """将等级和声望并排放在同一档位行上。"""
    value = f"job[{field!r}]"
    label_text = (f"{label!r} + ' ' + difficulty['minEnemyLevel'] + '–' + difficulty['maxEnemyLevel']"
        " + '级' + (difficulty['standing'] != null ? ' · ' + difficulty['standing'] + ' 声望' : '')")
    return (f'<span class="fornax-difficulty {field}" {expr("with", f"difficulty={value}")} '
        + f'{expr("if", value + " != null and " + value + " != ''")} {expr("text", label_text)}></span>')


fornax_live_jobs = (f'<ol class="fornax-live-jobs" role="list"><li {expr("each", "job : site['jobs']")}>'
    + '<div class="fornax-mission">'
    + f'<strong {expr("text", "job['missionType']")}></strong>'
    + f'<small {expr("if", "job['node'] != null and job['node'] != job['missionType']")} '
    + f'{expr("text", "job['node']")}></small>'
    + p("job['challengeDescription']") + '</div><div class="fornax-difficulties">'
    + fornax_difficulty('normal', '普通') + fornax_difficulty('steelPath', '钢铁') + '</div></li></ol>')
fornax_live_sites = use_visual('siteBounties', records("visual['siteBounties']",
    h("site['name']") + fornax_site_rewards("site['candidatePool']") + fornax_live_jobs, 'site', 'fornax-live-sites'))
fornax_jobs = f'<th:block {expr("unless", fornax_live)}>{fornax_current}</th:block>'
fornax_hero, fornax_heading = subject_summary('items', h("row['syndicate']") + compact_meta('row', expiry))
add('tau-bounties', '熔城赏金', records('items',
    fornax_heading + fornax_rotation + fornax_live_sites + fornax_jobs + fornax_sites + fornax_shared + fornax_other,
    layout='fornax-summary', bind='visual=visualItems != null and pos.index < visualItems.size() ? visualItems[pos.index] : null')
    + notice() + p("'当前没有熔城轮换数据'", 'notice', "(items == null or items.isEmpty()) and notice == null"),
    hero_details=fornax_hero,
    style=bounty_style + world_summary_style + """
.fornax-summary.record-list { padding-inline: 6px; }
.fornax-summary.record-list > .record-row { display: grid; gap: 8px; padding: 6px 3px; }
.fornax-summary .block > h2 { font-size: 24px; }
.fornax-status { margin: 0; padding: 4px 7px; font-size: 17px; color: var(--muted); }
.fornax-live-sites.record-list { padding: 0; background: transparent; box-shadow: none; }
.fornax-live-sites.record-list > .record-row { display: grid; grid-template-columns: minmax(0, 1fr);
  gap: 1px; padding: 3px 0; }
.fornax-live-sites h2 { padding: 4px 8px; margin: 0; color: var(--on-primary); background: var(--tint);
  border-radius: 8px; font-size: 22px; line-height: 1.22; }
.fornax-live-jobs { padding: 0; margin: 0; list-style: none; }
.fornax-live-jobs > li { display: flex; flex-wrap: wrap; gap: 2px 8px; align-items: baseline;
  padding: 5px 6px; margin: 0; }
.fornax-live-jobs > li + li { border-top: 1px solid var(--line); }
.fornax-mission { display: flex; flex-wrap: wrap; align-items: baseline; gap: 1px 8px; }
.fornax-mission strong { font-size: 21px; white-space: nowrap; }
.fornax-mission small { font-size: 16px; color: var(--muted); }
.fornax-mission p { margin: 0; font-size: 18px; color: var(--muted); }
.fornax-difficulties { display: flex; flex-wrap: wrap; margin-inline-start: auto; justify-content: end; gap: 3px 5px; }
.fornax-difficulties:empty { display: none; }
.fornax-difficulty { padding: 1px 6px; border-radius: 5px; background: var(--tint); color: var(--on-primary);
  font-size: 16px; font-weight: 600; line-height: 1.3; font-variant-numeric: tabular-nums; }
.fornax-difficulty.steelPath { background: #f6efd9; color: #634811; }
.fornax-sites > .record-row, .fornax-jobs > .record-row {
  display: grid; align-items: center; grid-template-columns: minmax(0, 1fr); gap: 4px; }
.fornax-sites > .record-row + .record-row, .fornax-jobs > .record-row + .record-row { border-top: 1px solid var(--line); }
.fornax-sites > .record-row > h3 { font-size: 25px !important; line-height: 1.16; color: #215b54; }
.fornax-site-rewards > strong { flex: none; white-space: nowrap; color: var(--on-primary); font-size: 17px; }
.fornax-reward-lists { display: flex; flex-wrap: wrap; flex: 1 1 12em; min-width: 0; gap: 3px 5px; }
.fornax-reward-lists > ul { min-width: 0; max-width: 100%; }
.fornax-summary .bounty-reward-grid h3 { font-size: 18px; }
.fornax-summary .fornax-shared > h2 { font-size: 21px; }
""")

# 市场、分析和系统输出使用各自的实际 VO，而非世界状态展示协议。
def metric(title, value, optional=False, platinum=False):
    text = f"({value}) ?: '—'"
    condition = ' ' + expr('if', f'!#strings.isEmpty({value})') if optional else ''
    formatted = (f'<p class="metric">{platinum_price(text)}</p>' if platinum
                 else f'<p class="metric" {expr("text", text)}></p>')
    return f'<article class="card"{condition}><small>{title}</small>{formatted}</article>'


def metric_grid(*tiles, platinum=False):
    return '<section class="grid metrics">' + ''.join(metric(*tile, platinum=platinum) for tile in tiles) + '</section>'


def market_icon(source):
    return (f'<span class="art" data-nnm-optional-art {expr("if", source + " != null and " + source + " != ''")}>'
            + img(source) + '</span>')


market_ducats = (f'<article class="card market-ducats" {expr("if", "ducats != null and ducats > 0")}>'
    + f'<small {expr("text", "ducatsLabel")}></small><p class="metric">'
    + price_value("ducats + ' 杜卡德'", 'ducats', 'ducatsIcon') + '</p></article>')
market_reputation_label = price_value("'市场信誉'", None, 'reputationIcon')
market_order = ('<div class="market-player">' + h("row['userName']") + p("row['status']", 'chip') + '</div>'
    + '<div class="market-order-details">'
    + compact_meta('row', [('direction','方向'), ('quantity','数量'), ('reputation','市场信誉'), ('updatedAt','订单更新')],
        labels={'reputation': market_reputation_label}, fixed_columns=True)
    + p("row['specifications']", 'muted') + '</div>'
    + f'<p class="metric market-price" {expr("if", "row['price'] != null")}>{platinum_price("row['price']")}</p>')
market_order_style = """
.hero .art { width: 48px; height: 48px; }
.hero .heading h1 { font-size: 32px; }
.hero .heading p { font-size: 19px; }
.market-summaries.grid.metrics {
  display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; align-items: stretch;
}
.market-summaries.grid.metrics:has(.market-usage) {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(240px, 1.45fr);
}
.market-summaries.grid.metrics:has(.market-ducats) { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.market-summaries.grid.metrics:has(.market-ducats):has(.market-usage) {
  grid-template-columns: repeat(3, minmax(0, 1fr)) minmax(246px, 1.65fr);
}
.market-summaries > .card {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  text-align: center; gap: 4px; min-width: 0;
}
.market-summaries.grid.metrics > .card > .metric {
  display: flex; align-items: center; justify-content: center; margin: 0;
}
.market-summaries .market-usage { align-items: center; margin: 0; }
.market-ducats .price-text { font-size: .78em; }
.market-usage p { font-size: 16px; line-height: 1.4; }
.market-orders > .record-row { display: grid;
  grid-template-columns: minmax(150px, 1.4fr) minmax(0, 3.8fr) minmax(max-content, .85fr);
  gap: 4px 12px; align-items: center; }
.market-price .price-value { white-space: nowrap; }
.market-player { display: flex; flex-wrap: wrap; align-items: center; gap: 3px 7px; }
.market-player h2 { font-size: 23px; overflow-wrap: anywhere; }
.market-player .chip { font-size: 16px; color: #176056; background: #e4f1ec; }
.market-order-details .inline-metadata {
  display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)) minmax(0, 1.85fr); align-items: center; gap: 4px 12px;
}
.market-order-details .inline-metadata > span { display: flex; flex-wrap: wrap; align-items: center; gap: 2px 5px; }
.market-order-details [data-field="direction"] { grid-column: 1; }
.market-order-details [data-field="quantity"] { grid-column: 2; }
.market-order-details [data-field="reputation"] { grid-column: 3; }
.market-order-details [data-field="updatedAt"] { grid-column: 4; }
.market-order-details .inline-metadata small { display: inline-flex; align-items: center; }
.market-order-details .inline-metadata strong { font-size: 19px; }
.market-order-details [data-field="updatedAt"] strong { white-space: nowrap; }
.market-order-details .inline-metadata .currency-icon { width: 21px; height: 21px; }
.market-order-details .muted { font-size: 16px; }
.market-price { display: flex; align-items: center; justify-self: end; white-space: nowrap; color: #2d527d; }
@media (max-width: 740px) {
  .market-summaries.grid.metrics:has(.market-usage) { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .market-summaries.grid.metrics:has(.market-ducats):has(.market-usage) {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .market-summaries .market-usage { grid-column: 1 / -1; }
  .market-summaries > .card { padding-inline: 4px; }
  .market-summaries > .card > .metric { font-size: clamp(19px, 4.8vw, 30px); }
  .market-orders > .record-row { grid-template-columns: minmax(0, 1fr) auto; }
  .market-order-details { grid-row: 2; grid-column: 1 / -1; }
}
@media (max-width: 460px) {
  .market-order-details .inline-metadata { display: flex; flex-wrap: wrap; }
}
"""
add('market', '市场订单',
    p("platform + ' · ' + filter", 'muted market-query', "platform != null and filter != null")
    + '<section class="grid metrics market-summaries">'
    + metric('最低售价', 'lowestSellPrice', platinum=True) + metric('最高收购价', 'highestBuyPrice', platinum=True)
    + market_ducats + command_usage('aside', 'command-usage market-usage') + '</section>'
    + records('orders', market_order, layout='market-orders') + notice(), subtitle='itemName', tag='pagination',
    subject_image='iconUrl', usage_in_body=True, style=market_order_style,
    description='itemDescription')

auction = (h("row['name'] ?: row['userName']")
           + f'<p class="metric" {expr("if", "row['buyoutPrice'] != null")}>{platinum_price("row['buyoutPrice']")}</p>'
           + fields('row', [('userName','卖家'), ('status','状态'), ('startingPrice','起价'),
                            ('topBid','最高出价'), ('specifications','规格'), ('masteryRank','段位'),
                            ('polarity','极性')], platinum_fields=('startingPrice', 'topBid'))
           + list_text('stat', "row['attributes']"))
add('market-lich', '玄骸拍卖', records('auctions', auction, layout='compact') + notice(),
    subtitle='weapon', tag='pagination', subject_image='iconUrl', description='itemDescription')
riven_market_units = "(stat['unit'] == 'percent' ? '%' : (stat['unit'] == 'multiplier' ? '×' : (stat['unit'] == 'seconds' ? ' 秒' : '')))"
riven_market_attributes = (f'<ul class="auction-stats" {expr("if", "row['attributes'] != null and !row['attributes'].isEmpty()")}> '
    + f'<li {expr("each", "stat : row['attributes']")} {expr("classappend", "stat['negative'] ? 'auction-negative' : ''")}>'
    + f'<span class="auction-stat-name" {expr("text", "(stat['negative'] ? '− ' : '+ ') + stat['name']")}></span>'
    + f'<b {expr("if", "stat['value'] != null")} {expr("text", f"stat['value'] + {riven_market_units}")}></b>'
    + f'<span class="auction-grade" {expr("if", "stat['grade'] != null")} '
    + f'{expr("text", "stat['grade']")}></span></li></ul>')
riven_market_style = usage_header_style + """
.riven-auctions > .record-row {
  display: grid; grid-template-columns: minmax(0, 1fr) minmax(98px, auto);
  align-items: center; gap: 5px 12px; padding-block: 8px;
}
.riven-auctions > .record-row:nth-child(even) { background: #f5f2fb; }
.riven-auction-heading {
  display: grid; align-items: center; grid-template-columns: minmax(0, 1.2fr) minmax(0, 1.15fr) minmax(0, 1fr);
  gap: 3px 12px;
  grid-column: 1; grid-row: 1;
}
.riven-auction-heading h3 { margin: 0; color: #442961; font-size: 22px; overflow-wrap: anywhere; }
.riven-auction-meta { grid-column: 2; display: flex; flex-wrap: wrap; align-items: baseline;
  gap: 2px 8px; color: var(--muted); font-size: 16px; line-height: 1.3; }
.riven-auction-meta p { margin: 0; font-size: inherit; }
.riven-auction-mastery { display: inline-flex; gap: 8px; white-space: nowrap; }
.riven-auction-seller { display: flex; flex-wrap: wrap; align-items: center; gap: 3px 6px; min-width: 0; }
.riven-auction-heading > .riven-auction-seller { grid-column: 3; }
.riven-auction-seller strong { font-size: 17px; overflow-wrap: anywhere; }
.riven-auction-seller small { font-size: 15px; }
.riven-auction-reputation { display: inline-flex; align-items: center; gap: 5px; }
.riven-auction-status { color: #226254; background: #e1f1ea; border-radius: 5px; padding: 1px 5px; }
.auction-stats { grid-column: 1 / -1; grid-row: 2; min-width: 0;
  display: flex; flex-wrap: wrap; align-items: center; gap: 4px 6px;
  list-style: none; margin: 0; padding: 0; }
.auction-stats > li {
  display: flex; flex-wrap: wrap; align-items: baseline; gap: 2px 5px; max-width: 100%; margin: 0;
  padding: 2px 6px; border: 1px solid #acdad0; border-radius: 5px; background: #e7f4f0; color: #165b4c;
  font-size: 17px; font-variant-numeric: tabular-nums;
}
.auction-stats > li.auction-negative { color: #922e49; background: #f8e9ef; border-color: #e7bbc9; }
.auction-stat-name { min-width: 0; overflow-wrap: anywhere; }
.auction-stats b { white-space: nowrap; }
.auction-grade { font-size: 14px; font-weight: 650; color: inherit; }
.auction-price {
  grid-column: 2; grid-row: 1; display: flex; flex-direction: column; align-items: end;
  justify-self: end; gap: 2px; white-space: nowrap; text-align: end;
}
.auction-price .metric { color: #753e80; font-size: 28px; }
.auction-price small { font-size: 14px; }
@media (max-width: 680px) {
  .riven-auction-heading { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .riven-auction-heading > .riven-auction-seller { grid-column: 1 / -1; }
}
@media (max-width: 560px) {
  .riven-auctions > .record-row { grid-template-columns: minmax(0, 1fr) auto; gap: 5px 8px; }
  .auction-price { align-self: start; }
}
"""
riven_market_meta = ('<div class="riven-auction-meta">'
    + p("row['specifications']", 'muted', "!#strings.isEmpty(row['specifications'])")
    + '<span class="riven-auction-mastery">'
    + f'<span {expr("if", "row['masteryRank'] != null")} {expr("text", "'段位 ' + row['masteryRank']")}></span>'
    + f'<span {expr("if", "!#strings.isEmpty(row['polarity'])")} {expr("text", "'极性 ' + row['polarity']")}></span>'
    + '</span></div>')
riven_market_order = ('<div class="riven-auction-heading">' + h("row['name'] ?: row['userName']", 3)
    + riven_market_meta
    + '<div class="riven-auction-seller">'
    + f'<strong {expr("if", "row['name'] != null")} {expr("text", "row['userName']")}></strong>'
    + f'<small class="riven-auction-status" {expr("if", "!#strings.isEmpty(row['status'])")} {expr("text", "row['status']")}></small>'
    + f'<small class="riven-auction-reputation" {expr("if", "row['reputation'] != null")}>{market_reputation_label} '
    + f'<b {expr("text", "row['reputation']")}></b></small></div></div>'
    + riven_market_attributes
    + f'<div class="auction-price" {expr("if", "row['buyoutPrice'] != null or row['startingPrice'] != null or row['topBid'] != null")}>'
    + f'<small {expr("if", "row['buyoutPrice'] == null and row['startingPrice'] != null")}>起拍</small>'
    + f'<strong class="metric" {expr("if", "row['buyoutPrice'] != null or row['startingPrice'] != null")}>'
    + f'{platinum_price("row['buyoutPrice'] ?: row['startingPrice']")}</strong>'
    + f'<small {expr("if", "row['topBid'] != null")}>最高出价 {platinum_price("row['topBid']")}</small></div>')
add('market-riven', '紫卡市场', records('auctions', riven_market_order, layout='riven-auctions') + notice(),
    subtitle='weapon', tag='pagination',
    style=riven_market_style, subject_image='iconUrl', usage_in_header=True,
    description='itemDescription')

chart = img('chart', 'chart') + p("'当前时间窗没有足够的价格记录。'", 'notice', "chart == null or chart == ''")
platinum_unit = price_value("'白金'", None, 'platinumIcon')
ducat_unit = price_value("'杜卡德'", None, 'ducatsIcon')
ducat_ratio_unit = f'<span class="price-unit-caption">{ducat_unit} / {platinum_unit}</span>'
chart_unit = f'<span class="price-unit-caption">单位 {platinum_unit}</span>'
market_trend_legend = (f'<figcaption class="market-trend-legend" {expr("if", "chart != null and chart != ''")}>'
    '<span class="trend-average">均价</span><span class="trend-median">中位参考</span></figcaption>')
market_trend_style = """
.market-trend-legend { display: flex; flex-wrap: wrap; gap: 4px 18px; font-size: 16px; font-weight: 650; }
.market-trend-legend > span { display: inline-flex; align-items: center; gap: 7px; }
.market-trend-legend > span::before { content: ""; inline-size: 24px; border-block-start: 2px solid currentColor; }
.market-trend-legend .trend-average { color: #bd3d30; }
.market-trend-legend .trend-median { color: #235fb0; }
.market-trend-legend .trend-median::before { border-block-start-style: dashed; }
""".strip()
product = '<section class="grid pair">'
for key, title in [('hours48','48 小时'), ('days90','90 天')]:
    summary = f"data['{key}']"
    product += (f'<article class="card compact" {expr("if", summary + " != null")} {expr("with", "summary=" + summary)}>'
                + f'<h2>{title}</h2>' + compact_meta('summary', [('volume','成交量'), ('turnover','估算成交额'),
                    ('average','均价'), ('median','中位参考')]) + '</article>')
product += ('</section><figure class="card">' + market_trend_legend + chart
    + f'<small>{chart_unit}。成交额和中位参考由成交统计分桶估算。</small></figure>')
add('market', '商品价格走势', f'<th:block {expr("if", "data != null")}>{product}</th:block>', 'product-trend', "data != null ? data['name'] : null",
    "data != null ? (data['window'] == 'HOURS_48' ? '48 小时成交' : '90 天成交') : null",
    style=market_trend_style, subject_image="data != null ? data['iconUrl'] : null",
    description="data != null ? data['description'] : null")

riven_trend = (f'<div class="block" {expr("with", "history=data['history']")}>'
               + metric_grid(('有效日均价',"history['weeklyAverage']"), ('今日参考',"history['today']"),
                             ('最高日参考',"history['maximum']"), ('最低日参考',"history['minimum']"))
               + p("'今日低价样本暂缺，后台任务负责补齐。'", 'notice', "history['todayPending'] == true")
               + '<figure class="card">' + chart + f'<small>近七日低价区挂牌参考，{chart_unit}。</small></figure>'
               + f'<div class="card">{fields("history", [("platform","平台"), ("daysWithData","有效天数"), ("todaySamples","今日有效挂牌")])}</div></div>')
add('riven-price-trend', '紫卡价格走势',
    f'<th:block {expr("if", "data != null and data['history'] != null")}>{riven_trend}</th:block>',
    subtitle="data != null ? data['weaponName'] : null", tag="'七日低价区'",
    subject_image="data != null ? data['iconUrl'] : null",
    description="data != null ? (data['description'] ?: data['weaponEnglishName']) : null")

relic_rewards = [('rarity','稀有度'), ('chance','概率 %'), ('relicName','所属遗物')]
add('relics', '遗物查询',
    records('items', f'<div class="heading">{img("row[\'iconUrl\']")}{h("row[\'relicName\']")}</div>'
          + fields('row', [('quality','精炼'), ('detailPagination','奖励分页'), ('resolutionMode','来源选择')])
          + inner("row['rewards']", 'rewardName', relic_rewards, '奖励', layout='relic-entries')
          + inner("row['drops']", 'location', [('rarity','稀有度'), ('chance','概率 %')], '获取地点',
              layout='relic-entries'), layout='wide')
    + records('rewards', h("row['rewardName']") + fields('row', relic_rewards), layout='relic-entries') + notice(),
    subtitle='query', tag='pagination', style=dense_header_style + """
.relic-entries > .record-row { padding: 6px 8px; }
.relic-entries .inline-metadata { justify-content: start; }
""")
add('translation', '翻译查询',
    records('items', h("row['displayName']") + fields('row', [('locale','语言'), ('recordKey','完整键')])) + notice(),
    subtitle='query')
add('forum-loadout', 'Warframe 配装',
    records('items', h("row['title']") + p("row['category']", 'chip') + p("row['url']", 'link'), layout='wide'))

for code, title in [('kuva-missions','赤毒任务'), ('steel-incursions','钢铁侵袭')]:
    add(code, title, records("entries != null ? entries['records'] : null",
            h("row['node']") + fields('row', [('planet','星球'), ('missionType','任务'), ('enemy','阵营'),
                                              ('activation','开始'), ('expiry','结束')]),
            condition="entries != null and !entries['records'].isEmpty()") + notice(),
        tag="entries != null ? '共 ' + entries['total'] + ' 条' : null")
vendor_weapons = inner("row['weapons']", None, [('element','元素'), ('bonusPercent','加成 %'), ('bonusSource','来源')],
    body=f'<div class="heading">{img("entry[\'imageUrl\']")}{h("entry[\'name\']", 3)}</div>' + prices("entry['prices']"),
    layout='vendor-weapons')
vendor_hero, vendor_heading = subject_summary('vendors', h("row['label']")
    + compact_meta('row', [('round','轮次'), ('expiry','截止'), ('batch','批次')]))
add('weapon-vendors', '玄骸武器', records('vendors', vendor_heading + vendor_weapons, layout='vendor-rounds'),
    hero_details=vendor_hero, style=dense_header_style + world_summary_style + """
.vendor-rounds > .record-row { display: grid; padding: 8px; gap: 5px; }
.vendor-weapons .record-row { padding: 5px 0; gap: 4px 8px; }
.vendor-weapons .heading h3 { min-width: 0; font-size: 16px; line-height: 1.2; }
.vendor-weapons .thumb { width: 30px; height: 30px; padding: 2px; }
.vendor-weapons .inline-metadata { justify-content: start; }
.vendor-weapons .chip { font-size: 14px; padding: 2px 5px; }
""")

add('status', 'NnmBot 运行状态', metric_grid(('运行时长','uptime'), ('内存','memory'), ('已注册插件','pluginCount'))
    + metric_grid(('Java','javaVersion'), ('机器人账号','accountId'), ('会话','scope')))
add('sign-in', '群组签到', metric_grid(('当前积分','points'), ('累计获得','totalEarned'), ('累计消耗','totalSpent')))
jm_style = """
main { padding: var(--page-inset); }
main > :not(:first-child) { margin-top: 8px; }
.hero { padding: 12px 16px; gap: 6px 14px; }
.hero h1 { font-size: 30px; }
.hero p { margin-top: 3px; font-size: 19px; }
.jm-chapters > .record-row { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: 8px; padding: 6px 8px; align-items: start; }
.jm-chapters .chip { min-width: 29px; justify-content: center; padding: 2px 5px; }
.jm-chapters h3 { font-size: 17px; line-height: 1.3; padding-top: 2px; }
.jm-pagination { padding-inline: 4px; font-size: 16px; }
.jm-usage { padding: 10px 14px; }
.jm-usage .usage { white-space: pre-wrap; }
""".strip()
add('jm', 'JM 章节目录',
    records('chapters', p("row['number']", 'chip') + h("row['title']", 3),
        layout='jm-chapters')
    + p("('第 ' + page + ' / ' + totalPages + ' 页 · 共 ' + chapterCount + ' 章')", 'jm-pagination muted', 'page != null'),
    'catalog', 'title', "albumId != null ? '作品 ' + albumId : null", style=jm_style)

def ranked_section(title, source, detail=None):
    rows = (f'<li {expr("each", "stat : " + source)}>'
            + f'<strong {expr("text", "stat['name']")}></strong>'
            + (f'<small {expr("text", detail)}></small>' if detail else '') + '</li>')
    return section(title, '<ol class="ranked" role="list">' + rows + '</ol>', source + " != null and !" + source + ".isEmpty()")


def value_unit(unit, code=None):
    distance = f"{unit} == 'meters'"
    if code:
        distance += f" or ({unit} == 'scalar' and ({code} == 'punch_through' or {code} == 'range'))"
    return (f"({unit} == 'percent' ? '%' : ({unit} == 'seconds' ? ' 秒' : "
            f"({distance} ? ' m' : ({unit} == 'multiplier' ? '×' : ''))))")


range_unit = value_unit("ref['units']", "attr['code']")
observed_unit = value_unit("attr['observedUnit']", "attr['code']")
fusion_unit = value_unit("row['unit']")
riven_range_ready = "ref != null and ref['lower'] != null and ref['upper'] != null"
riven_range_decimals = "(ref['units'] == 'percent' ? 1 : 2)"
riven_range_value = (f"#numbers.formatDecimal(ref['lower'], 1, {riven_range_decimals}) + {range_unit} + ' ～ ' + "
                     f"#numbers.formatDecimal(ref['upper'], 1, {riven_range_decimals}) + {range_unit}")
riven_range = (
    '<div class="riven-range">'
    + f'<strong class="riven-range-details" {expr("if", riven_range_ready)} {expr("text", riven_range_value)}></strong>'
    + f'<meter class="riven-meter" min="0" max="1" aria-label="满级参考区间内的品质，从低到高" '
    + expr('if', "ref != null and ref['status'] == 'IN_RANGE' and ref['rollPosition'] != null") + ' '
    + expr('value', "ref['rollPosition']") + '></meter>'
    + p("'—'", 'riven-range-pending muted', f'!({riven_range_ready})') + '</div>')
riven_grade_class = ("#strings.startsWith(ref['grade'], 'S') or #strings.startsWith(ref['grade'], 'A') "
                     "? 'riven-grade-high' : (#strings.startsWith(ref['grade'], 'C') ? 'riven-grade-low' : '')")
riven_quality = (
    '<div class="riven-quality">'
    + f'<strong class="riven-grade" {expr("if", "ref != null and ref['grade'] != null")} '
    + f'{expr("classappend", riven_grade_class)} {expr("text", "ref['grade']")}></strong>'
    + f'<span class="riven-outside" {expr("if", "ref != null and ref['status'] == 'OUT_OF_RANGE'")}>超出区间</span>'
    + p("'—'", 'riven-range-pending muted', "ref == null or (ref['grade'] == null and ref['status'] != 'OUT_OF_RANGE')")
    + f'<small class="riven-deviation" {expr("if", "ref != null and ref['deviationPercent'] != null")} '
    + expr("text", "'偏差 ' + (ref['deviationPercent'] > 0 ? '+' : '') + #numbers.formatDecimal(ref['deviationPercent'], 1, 1) + '%'")
    + '></small></div>')
riven_stats = (
    '<section class="card"><h2>卡面词条</h2>'
    + f'<div class="riven-stat-list" {expr("if", "attributes != null and !attributes.isEmpty()")}>'
    + '<div class="riven-stat-head"><span>词条</span><span>卡面值</span><span>满级参考区间</span><span>评级</span></div>'
    + f'<article class="riven-stat" {expr("each", "attr, i : attributes")} '
    + expr('classappend', "attr['negative'] == true ? 'riven-negative' : ''") + ' '
    + expr('with', "ref=referenceRanges == null or i.index >= referenceRanges.size() ? null : referenceRanges[i.index]")
    + '><div class="riven-stat-identity"><div class="riven-stat-name">'
    + h("attr['displayName']", 3)
    + f'<span class="riven-polarity" {expr("if", "attr['value'] != null or attr['negative'] == true")} '
    + f'{expr("text", "attr['negative'] ? '负' : '正'")}></span>'
    + f'<span class="hot-marker" {expr("each", "tip : insights == null or insights['guidance'] == null ? "
        "null : insights['guidance'][attr['negative'] == true ? 'negative' : 'positive']")} '
    + f'{expr("if", "attr['code'] != null and tip['code'] == attr['code']")}>热门</span></div></div>'
    + '<div class="riven-observed">'
    + f'<strong {expr("text", f"attr['value'] == null ? '—' : attr['value'] + {observed_unit}")}></strong>'
    + f'<small {expr("if", "rank != null and rank < 8 and ref != null and ref['maxRankValue'] != null")} '
    + expr("text", f"'满级 ' + #numbers.formatDecimal(ref['maxRankValue'], 1, {riven_range_decimals}) + {range_unit}")
    + '></small></div>'
    + riven_range + riven_quality + '</article></div>'
    + p("'卡面词条待确认'", 'muted', "(attributes == null or attributes.isEmpty()) and negativeAny != true")
    + p("'筛选条件 · 任意负面'", 'chip', 'negativeAny == true')
    + f'<div class="block" {expr("if", "weaponConfirmed != true and weaponCandidates != null and !weaponCandidates.isEmpty()")}>'
    + '<h3>武器候选</h3>' + list_text('candidate', 'weaponCandidates') + '</div>'
    + '</section>')
riven_weapons_available = "insights['compatibleWeapons'] != null and !insights['compatibleWeapons'].isEmpty()"
riven_weapons = section('适用武器', records("insights['compatibleWeapons']",
    '<div class="heading">' + artwork("row") + '<div>' + h("row['name']", 3)
    + p("row['englishName']", 'weapon-original-name') + '</div></div>', layout='weapon-gallery', row_class='tile'),
    riven_weapons_available)
riven_guide = "insights['guidance']"
riven_guide_available = f"insights != null and {riven_guide} != null and (" + " or ".join(
    f"({riven_guide}['{field}'] != null and !{riven_guide}['{field}'].isEmpty())"
    for field in ('positive', 'negative', 'synergies')) + ")"
riven_hot = (
    f'<div class="card riven-source" {expr("if", "showGuide")} {expr("with", f"guide={riven_guide}")}>'
    + f'<h2>热门词条 <small {expr("if", "guide['source'] != null")} {expr("text", "guide['source']")}></small></h2>'
    + p("(guide['variantSpecific'] ? '适用变体 · ' : '适用武器族 · ') + guide['weapon']", 'muted',
        "guide['weapon'] != null and guide['notice'] == null")
    + '<div class="riven-rankings">'
    + ranked_section('热门正面', "guide['positive']")
    + ranked_section('热门负面', "guide['negative']") + '</div>'
    + section('词条搭配', records("guide['synergies']", p("#strings.listJoin(row['stats'], ' · ')"), layout='compact',
        row_class='tile'), "guide['synergies'] != null and !guide['synergies'].isEmpty()")
    + '</div>')
riven_dps_available = ("insights != null and insights['dps'] != null and insights['dps']['bonuses'] != null "
    "and !insights['dps']['bonuses'].isEmpty()")
riven_dps_has_frequency = ("(dps['positive'] != null and !dps['positive'].isEmpty()) "
    "or (dps['negative'] != null and !dps['negative'].isEmpty())")
riven_dps = (
    f'<div class="card riven-source" {expr("if", riven_dps_available)} {expr("with", "dps=insights['dps']")}>'
    + '<h2>DPS 第一名 <small>WFSim</small></h2>'
    + compact_meta('dps', [('weapon', '武器'), ('mode', '形态'), ('benchmark', '基准'), ('score', '评分')])
    + '<div class="riven-dps-layout"><div class="riven-dps-build">'
    + p("#strings.listJoin(dps['bonuses'], ' · ')", 'strong')
    + p("'负面 · ' + dps['malus']", 'muted', "dps['malus'] != null")
    + '</div>'
    + f'<div class="riven-dps-frequency" {expr("if", riven_dps_has_frequency)}>'
    + p("'词条频次 · ' + dps['sampleCount'] + ' 套配装'", 'muted', "dps['sampleCount'] > 1")
    + '<div class="riven-rankings">'
    + ranked_section('正面词条', "dps['positive']", "stat['appearances'] + ' 次'")
    + ranked_section('负面词条', "dps['negative']", "stat['appearances'] + ' 次'") + '</div>'
    + '</div></div></div>')
riven_splice_available = "insights != null and insights['splices'] != null and !insights['splices'].isEmpty()"
riven_splice_partner = ("'+ ' + (#strings.startsWith(row['partner'], '+') "
    "? #strings.trim(#strings.substring(row['partner'], 1)) : row['partner'])")
riven_splices = section('卡面融合预览',
    f'<div class="riven-splice-groups" {expr("with", "splices=insights['splices']")}>'
    + f'<article class="tile riven-splice-group" {expr("each", "source : #sets.toSet(splices.![#this['source']])")}>'
    + h('source', 3)
    + '<ul class="riven-splice-options">'
    + f'<li {expr("each", "row : splices.?[#this['source'] == #ctx.getVariable('source')]")}>'
    + '<span class="riven-splice-recipe">'
    + f'<span class="muted" {expr("text", riven_splice_partner)}></span>'
    + '<span aria-hidden="true">→</span>'
    + f'<strong {expr("text", "row['target']")}></strong></span>'
    + f'<span class="riven-splice-result" {expr("if", "row['estimate'] != null")}>'
    + f'<strong {expr("text", f"'约 ' + #numbers.formatDecimal(row['estimate'], 1, 1) + {fusion_unit}")}></strong>'
    + f'<span class="riven-grade" {expr("if", "row['grade'] != null")} {expr("text", "row['grade']")}></span></span>'
    + '</li></ul></article></div>', riven_splice_available)
def riven_fact(label, value, extra=''):
    return (f'<div {expr("if", value + " != null")}><dt>{label}</dt>'
            f'<dd class="metric" {expr("text", value)}></dd>{extra}</div>')


riven_family_name = "insights == null ? null : insights['englishName']"
riven_type_label = ("weaponType == 'archgun' ? '空战枪' : (weaponType == 'rifle' ? '步枪' : "
                    "(weaponType == 'shotgun' ? '霰弹枪' : (weaponType == 'pistol' ? '手枪' : "
                    "(weaponType == 'melee' ? '近战' : weaponType))))")
riven = (
    '<div class="riven-board"><header class="hero riven-hero"><div class="heading">'
    + command_title_icon() + '<div><small>紫卡分析</small>'
    + h("weaponConfirmed == true ? weaponName : '武器待确认'", 1)
    + f'<span class="riven-family" {expr("if", f"({riven_family_name}) != null and ({riven_family_name}) != weaponName")} '
    + f'{expr("text", riven_family_name)}></span>'
    + f'<span class="chip" {expr("if", "weaponType != null and !weaponType.isEmpty()")} '
    + f'{expr("text", riven_type_label)}></span></div></div><dl class="riven-meta">'
    + riven_fact('卡片等级', "(rank == null ? '待确认' : rank)",
        f'<small {expr("if", "rankInferred == true")}>推算</small>')
    + riven_fact('段位需求', 'masteryRank')
    + riven_fact('卡型', "(insights == null ? null : insights['layout'])")
    + riven_fact('倾向', "(insights == null ? null : insights['disposition'])")
    + '</dl>' + command_watermark() + '</header>'
    + p("'等级候选 · ' + #strings.listJoin(rankCandidates, '、')", 'notice',
        "rankCandidates != null and !rankCandidates.isEmpty()")
    + f'<div class="riven-overview" {expr("with", f"showGuide={riven_guide_available}")}><div class="riven-column">'
    + riven_stats + riven_splices + '</div>'
    + f'<aside class="riven-column riven-rail" {expr("if", f"showGuide or (insights != null and {riven_weapons_available})")}>'
    + riven_hot + riven_weapons + '</aside></div>' + riven_dps
    + section('识别原文', list_text('line', 'rawLines'),
        "weaponConfirmed != true and rawLines != null and !rawLines.isEmpty()") + '</div>')
riven_style = """
.riven-hero { gap: 10px 18px; }
.riven-hero h1 { font-size: 36px; margin: 2px 0 4px; }
.riven-hero small, .riven-family { font-size: 15px; color: var(--on-primary); }
.riven-family { margin-inline-end: 8px; }
.riven-board .weapon-gallery .art:not(.layers) {
  inline-size: 54px; block-size: 54px; grid-template: minmax(0, 1fr) / minmax(0, 1fr); place-items: center;
}
.riven-board .weapon-gallery .art > .item-image { display: block; min-width: 0; min-height: 0; object-position: center; }
.riven-meta { gap: 4px; }
.riven-meta > div { display: grid; grid-template-columns: auto auto; gap: 0 4px; align-items: baseline;
  padding: 6px 9px; background: #f2f6fe; border-radius: 10px; }
.riven-meta dt { grid-column: 1 / -1; font-size: 14px; }
.riven-meta .metric { font-size: 22px; }
.riven-stat, .riven-stat-head { display: grid; grid-template-columns: minmax(0, 1.1fr) minmax(67px, .8fr)
  minmax(104px, 1.22fr) minmax(75px, .65fr); align-items: center; gap: 3px 8px; }
.riven-stat-head { padding: 5px 6px; background: var(--tint); color: var(--muted);
  font-size: 15px; font-weight: 670; border-radius: 8px; }
.riven-stat { padding: 7px 6px; min-height: 55px; border-bottom: 1px solid var(--line); color: var(--on-primary); }
.riven-stat:last-child { border-bottom: 0; padding-bottom: 0; }
.riven-stat-name { display: flex; align-items: baseline; flex-wrap: wrap; gap: 3px 6px; }
.riven-stat-name h3 { min-width: 0; overflow-wrap: anywhere; font-size: 18px; }
.riven-stat-name .hot-marker { margin: 0; padding-block: 1px; }
.riven-polarity { padding: 0 4px; border-radius: 5px; background: var(--tint); font-size: 13px; font-weight: 650; }
.riven-observed, .riven-range, .riven-quality { display: grid; align-content: center; gap: 3px;
  font-variant-numeric: tabular-nums; }
.riven-observed strong { font-size: 23px; line-height: 1.14; white-space: nowrap; }
.riven-observed small, .riven-deviation { font-size: 13px; }
.riven-grade { justify-self: start; padding: 0 7px; border-radius: 6px; background: var(--tint); font-size: 21px; font-weight: 750; }
.riven-grade-high { background: #e0f4e7; color: #176541; }
.riven-grade-low { background: #ffefd7; color: #823f13; }
.riven-negative { color: #982e47; background: #fff3f4; }
.riven-negative .riven-polarity { background: #fbe0e5; }
.riven-range { min-width: 0; }
.riven-range-details { font-size: 15px; color: var(--on-primary); }
.riven-range-pending { font-size: 15px; }
.riven-outside { color: #982e47; font-size: 14px; font-weight: 680; }
.riven-meter { display: block; width: 100%; height: 8px; appearance: none; }
.riven-meter::-webkit-meter-bar { background: var(--tint); border: 0; border-radius: 99px; }
.riven-meter::-webkit-meter-optimum-value { background: var(--primary); border-radius: 99px; }
.riven-meter::-moz-meter-bar { background: var(--primary); border-radius: 99px; }
.riven-negative .riven-meter::-webkit-meter-optimum-value { background: #b84a64; }
.riven-negative .riven-meter::-moz-meter-bar { background: #b84a64; }
.riven-splice-groups { display: grid; grid-template-columns: fit-content(36%) minmax(0, 1fr); gap: 7px; }
.riven-splice-group { display: grid; grid-column: 1 / -1; grid-template-columns: subgrid;
  align-items: center; gap: 8px; color: var(--on-primary); }
.riven-splice-options { display: flex; flex-wrap: wrap; gap: 5px; min-width: 0; margin: 0;
  padding: 0 0 0 8px; list-style: none; border-left: 1px solid var(--line); }
.riven-splice-options > li, .riven-splice-recipe, .riven-splice-result { display: flex; flex-wrap: wrap;
  align-items: baseline; gap: 2px 6px; min-width: 0; }
.riven-splice-options > li { flex: 1 1 140px; justify-content: space-between; align-content: center;
  margin: 0; padding: 4px 7px; background: var(--card); border-radius: 8px; font-size: 16px; }
.riven-splice-result { flex: none; gap: 8px; margin-inline-start: auto; white-space: nowrap;
  font-variant-numeric: tabular-nums; }
.riven-splice-result .riven-grade { margin: 0; }
.riven-dps-layout { display: grid; align-items: start; gap: 8px; }
.riven-dps-layout:has(.riven-dps-frequency) { grid-template-columns: minmax(170px, .7fr) minmax(0, 1.3fr); }
.riven-dps-build { padding: 6px 9px; background: var(--tint); border-radius: 9px; }
.riven-dps-frequency > p { margin-bottom: 5px; font-size: 16px; }
.riven-dps-frequency .ranked small { white-space: nowrap; }
@media (max-width: 740px) {
  .riven-dps-layout:has(.riven-dps-frequency) { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 520px) {
  .riven-stat, .riven-stat-head { grid-template-columns: minmax(0, 1fr) 70px minmax(116px, 1fr) 75px; gap: 4px; }
  .riven-stat-name h3, .riven-observed strong { font-size: 16px; }
  .riven-range-details, .riven-stat-head, .riven-outside { font-size: 13px; }
  .riven-splice-groups { grid-template-columns: minmax(0, 1fr); }
  .riven-splice-options { padding-inline-start: 0; border: 0; }
}
""".strip()
add('riven-analyse', '紫卡分析', riven, style=riven_style, show_heading=False)

# 同一主词条的配方共用一行，按可用组合数平分右侧空间。
def fusion_stat(value, role, operator=''):
    """操作符、元素图标和词条名称同行，数值范围随所属词条显示。"""
    sign = f'<b>{operator}</b>' if operator else ''
    return (f'<div class="fusion-stat {role}" {expr("with", "stat=" + value)}>'
        + '<div class="fusion-name">' + sign + img("stat['imageUrl']", 'fusion-icon')
        + h("stat['name']", 3) + '</div>' + p("stat['rangeText']", 'fusion-range') + '</div>')


fusion_recipes = (f'<div class="fusion-recipes"><div {expr("each", "recipe : row['recipes']")}>'
    + fusion_stat("recipe['partner']", 'fusion-partner', '＋')
    + fusion_stat("recipe['result']", 'fusion-result', '→') + '</div></div>')
fusion_table = ('<div class="grid fusion-table" role="list" data-nnm-fixed-columns '
    + expr('if', 'directions != null and !directions.isEmpty()') + '>'
    + f'<article role="listitem" {expr("each", "row : directions")}>'
    + fusion_stat("row['source']", 'fusion-source') + fusion_recipes + '</article></div>')
fusion_refs = (f'<div class="fusion-refs" {expr("with", "insights=references")}>'
    + f'<div {expr("with", f"showGuide={riven_guide_available}")}>' + riven_hot
    + p("insights != null and insights['guidance'] != null and !#strings.isEmpty(insights['guidance']['notice'])"
        " ? insights['guidance']['notice'] : '暂无该武器的市场推荐'", 'muted', '!showGuide')
    + '</div>' + riven_dps + p("'暂无该武器的 DPS 推荐'", 'muted', f'!({riven_dps_available})') + '</div>')
fusion_style = """
.fusion-table > article { display: grid; grid-template-columns: max(156px, 19%) minmax(0, 1fr); align-items: center;
  padding: 6px 8px; gap: 8px; border-radius: 8px; background: var(--tint); color: var(--on-primary); }
.fusion-recipes { display: grid; grid-auto-flow: column; grid-auto-columns: minmax(0, 1fr);
  grid-template-rows: auto auto; gap: 3px 6px; padding-inline-start: 8px; border-inline-start: 1px solid var(--line); }
.fusion-recipes > div { display: grid; grid-row: span 2; grid-template-rows: subgrid; padding: 5px 6px;
  background: var(--card); border-radius: 7px; }
.fusion-stat, .fusion-name { display: flex; align-items: center; gap: 4px; min-width: 0; }
.fusion-stat { flex-wrap: wrap; justify-content: space-between; row-gap: 1px; font-variant-numeric: tabular-nums; line-height: 1.25; }
.fusion-name h3 { font-size: 17px; line-height: 1.25; text-wrap: balance; }
.fusion-recipes .fusion-range { margin-inline-start: auto; }
.fusion-icon { flex: none; width: 21px; height: 21px; object-fit: contain; }
.fusion-source { flex-direction: column; align-items: start; row-gap: 4px; padding-inline-start: 3px; }
.fusion-source h3 { font-size: 19px; }
.fusion-source .fusion-icon { width: 25px; height: 25px; }
.fusion-range { font-size: 15px; flex: none; max-width: 100%; }
.fusion-source .fusion-range, .fusion-result .fusion-range { font-size: 16px; font-weight: 680; }
.fusion-partner, .fusion-source .fusion-range { color: var(--muted); }
.fusion-partner h3 { font-weight: 500; }
.fusion-name b { flex: none; width: 1em; font-size: 17px; font-weight: 550; }
.fusion-title { margin-inline-start: auto; text-align: end; }
.hero .fusion-title p { font-size: 16px; color: var(--muted); font-weight: 500; }
.fusion-refs { display: grid; gap: 9px; }
.fusion-refs .riven-rankings { align-items: start; }
.fusion-refs .riven-rankings .block { margin-top: 6px; }
.fusion-refs .riven-dps-build { margin-block: 6px; font-size: 19px; }
.fusion-refs .ranked small { white-space: nowrap; }
@media (min-width: 641px) {
  .fusion-recipes > div:only-child { grid-template-rows: auto; grid-template-columns: repeat(2, minmax(0, 1fr));
    align-content: center; column-gap: 18px; }
}
@media (641px <= width <= 1000px) {
  .fusion-recipes:has(> :nth-child(3)) .fusion-name { gap: 3px; }
  .fusion-recipes:has(> :nth-child(3)) :is(h3, b) { font-size: 16px !important; }
}
@media (max-width: 640px) {
  .fusion-table > article { padding: 5px 3px; gap: 3px; grid-template-columns: max(94px, 23%) minmax(0, 1fr); }
  .fusion-recipes { padding-inline-start: 3px; gap: 3px; }
  .fusion-recipes > div { padding: 4px 2px; }
  .fusion-name { gap: 1px; }
  .fusion-name b { width: .85em; }
  .fusion-recipes:has(> :nth-child(3)) .fusion-name h3 { font-size: 13px !important; }
  .fusion-name :is(b, h3) { font-size: 14px !important; }
  .fusion-name .fusion-icon { width: 15px; height: 15px; }
  .fusion-stat .fusion-range { font-size: 12px; }
  .fusion-source { padding-inline-start: 0; }
}
"""
add('riven-splice', '紫卡融合', fusion_table
    + p("'暂无该武器类别的已收录配方'", 'notice', 'directions == null or directions.isEmpty()') + fusion_refs,
    hero_details='<div class="fusion-title">' + h('weaponName')
        + p("layout + ' · 满级正词条参考范围'", on="layout != null") + '</div>', style=fusion_style)


usage = '<article class="card">' + p("#ctx.getVariable('使用说明')", 'usage') + '</article>'

def quote_currency(value, icon, unit):
    return ('<div class="quote-money">' + f'<strong {expr("text", value + " ?: '—'")}></strong>'
        + f'<span data-nnm-optional-art title="{unit}" {expr("if", value + " != null")}>'
        + img(icon, 'currency-icon') + '</span></div>')


def quote_total(label, value, icon, unit, counted):
    coverage = f"{counted} + ' / ' + totals['screenshotCount'] + ' 格已计入'"
    return (f'<div class="quote-total"><span class="price-unit-caption">{label}</span>'
        + f'<strong class="quote-money">{price_value(value + " + " + repr(" " + unit), value, icon)}</strong>'
        + p(coverage, 'muted', f"{counted} < totals['screenshotCount']") + '</div>')


batch_totals = (f'<section class="card quote-totals" {expr("if", "totals != null")}>'
    + '<h2>截图合计' + f'<small {expr("text", "totals['screenshotCount'] + ' 格'")}></small></h2>'
    + quote_total('折算价', "totals['platinum']", 'platinumIcon', '白金', "totals['pricedCount']")
    + quote_total('总数', "totals['ducats']", 'ducatsIcon', '杜卡德', "totals['ducatCount']") + '</section>')
quote_ratio = ('<div class="quote-money">' + f'<span {expr("text", "quote['ratio'] ?: '—'")}></span>'
    + f'<span class="quote-ratio-icon" data-nnm-optional-art aria-hidden="true" {expr("if", "quote['ratio'] != null")}>'
    + img('ducatsIcon', 'currency-icon ratio-ducats') + img('platinumIcon', 'currency-icon ratio-platinum') + '</span></div>')
batch_quotes = (f'<table class="batch-quotes"><thead><tr><th>物品</th><th>{ducat_ratio_unit}</th>'
    + f'<th>{ducat_unit}</th><th><span class="price-unit-caption">成交参考价 {platinum_unit}</span></th></tr></thead>'
    + f'<tbody><tr {expr("each", "quote : items")}>'
    + f'<td><div class="heading">{market_icon("quote['iconUrl']")}{h("quote['name']", 3)}'
    + f'<span class="chip quote-count" {expr("if", "quote['screenshotQuantity'] != null and quote['screenshotQuantity'] > 1")} '
    + f'{expr("text", "'×' + quote['screenshotQuantity']")}></span></div></td>'
    + '<td>' + quote_ratio + '</td>'
    + '<td>' + quote_currency("quote['ducats']", 'ducatsIcon', '杜卡德') + '</td>'
    + '<td>' + quote_currency("quote['price']", 'platinumIcon', '白金') + p("quote['notice']", "muted")
    + '</td></tr></tbody></table>')
add('market-batch-price', '批量查价', batch_totals + '<section class="card">' + batch_quotes + '</section>',
    subtitle="'参考价取自上日成交加权均价'",
    style="""
.batch-quotes th:not(:first-child), .batch-quotes td:not(:first-child) { text-align: end; white-space: nowrap; }
.batch-quotes th, .batch-quotes td { padding: 4px 8px; }
.batch-quotes td { font-size: 19px; font-variant-numeric: tabular-nums; }
.batch-quotes .art { width: 32px; height: 32px; }
.batch-quotes .heading { gap: 7px; }
.batch-quotes td p { font-size: 16px; }
.quote-money { display: flex; align-items: center; justify-content: end; gap: 5px; color: var(--on-primary); }
.quote-money .currency-icon { width: 24px; height: 24px; }
.quote-money > span:empty { display: none; }
.quote-ratio-icon { display: inline-grid; flex: none; width: 24px; height: 24px; border-radius: 6px; background: #eef0f3; }
.quote-ratio-icon img { grid-area: 1 / 1; background: transparent; }
.ratio-ducats { clip-path: polygon(0 0, 100% 0, 0 100%); }
.ratio-platinum { clip-path: polygon(100% 0, 100% 100%, 0 100%); }
.quote-ratio-icon:not(:has(img + img)) { display: none; }
.quote-count { white-space: nowrap; }
.quote-totals { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.quote-totals > :not(:first-child) { margin-top: 0; }
.quote-totals h2 { grid-column: 1 / -1; }
.quote-totals h2 small { margin-inline-start: 8px; font-size: 15px; color: var(--muted); }
.quote-total { min-width: 0; padding: 6px 12px; border-radius: 12px; background: var(--tint); }
.quote-total .quote-money { justify-content: start; font-size: 25px; }
.quote-total .muted { font-size: 14px; }
.batch-quotes .price-unit-caption, .batch-quotes .price-value { white-space: nowrap; }
@media (max-width: 520px) {
  .batch-quotes :is(th, td) { padding-inline: 3px; }
  .batch-quotes th { font-size: 14px; }
  .batch-quotes .heading { gap: 3px; flex-wrap: wrap; }
  .batch-quotes .heading h3 { font-size: 16px; }
  .batch-quotes .quote-money { font-size: 16px; }
}
""")
add('jm', 'JM 下载用法', '<article class="card jm-usage">'
    + p("#ctx.getVariable('使用说明')", 'usage') + '</article>', 'usage', style=jm_style)
help_layout = dense_header_style + """
.help-catalog.record-list { padding: 2px 9px; }
.help-catalog.record-list > .record-row { display: grid; align-items: start;
  grid-template-columns: minmax(92px, 110px) minmax(0, 1fr); gap: 5px 10px; padding: 8px 5px; }
.help-catalog h2 { padding-block: 3px; font-size: 20px; line-height: 1.3; color: var(--on-primary); }
.help-catalog ul { display: flex; flex-wrap: wrap; gap: 4px 6px; padding: 0; margin: 0; list-style: none; }
.help-catalog li { padding: 2px 7px; margin: 0; border-radius: 7px; background: var(--tint);
  font-size: 19px; line-height: 1.35; font-weight: 600; }
@media (max-width: 460px) {
  .help-catalog.record-list > .record-row { grid-template-columns: minmax(0, 1fr); }
}
"""
add('help', '命令帮助', records('sections', h("section['name']") + list_text('command', "section['commands']"),
    'section', 'help-catalog') + p("'当前没有启用的命令'", 'notice', "sections == null or sections.isEmpty()"),
    style=help_layout)
add('watch-list', '我的订阅', records('rules', h("row['type']", 3)
    + compact_meta('row', [('key', '匹配项'), ('value', '条件')]))
    + p("'当前没有启用的蹲任务'", 'notice', "rules == null or rules.isEmpty()"))
for code, title in [('gold-trash', '金垃圾'), ('silver-trash', '银垃圾')]:
    add(code, title, notice() + records('periods', h("row['name']")
        + records("row['items']", '<div class="heading">' + market_icon("entry['iconUrl']")
            + h("entry['name']", 3) + '</div>' + compact_meta('entry', [
            ('ducats', '杜卡德金币'), ('weightedPrice', '加权均价'),
            ('ducatsPerPlatinum', '金币/白金'), ('volume', '成交量')], labels={
                'ducats': ducat_unit, 'ducatsPerPlatinum': ducat_ratio_unit,
                'weightedPrice': f'<span class="price-unit-caption">加权均价 {platinum_unit}</span>',
            }), var='entry', layout='tiles')
        + p("'此页没有匹配的成交统计'", 'muted', "row['items'] == null or row['items'].isEmpty()")),
        tag="page == null ? null : '第 ' + page + ' 页'")
rank_table = (
    f'<table class="equipment-ranking" {expr("if", "groups != null and !groups.isEmpty()")} '
    + f'{expr("classappend", "riven == true ? 'riven-prices' : null")}>'
    + '<colgroup><col class="rank-number"><col><col class="rank-price"><col class="rank-price">'
    + f'<col class="rank-volume" {expr("if", "showVolume == true")}></colgroup><thead><tr>'
    + '<th scope="col" class="rank-position">名次</th><th scope="col">物品</th>'
    + f'<th scope="col" {expr("text", "firstMetric")}></th>'
    + f'<th scope="col" {expr("text", "secondMetric")}></th>'
    + f'<th scope="col" {expr("if", "showVolume == true")}>成交量</th></tr></thead>'
    + f'<tbody {expr("each", "group : groups")}>'
    + f'<tr class="rank-group" {expr("if", "group['label'] != null")}>'
    + f'<th scope="rowgroup" {expr("colspan", "showVolume == true ? 5 : 4")} {expr("text", "group['label']")}></th></tr>'
    + f'<tr {expr("each", "row : group['entries']")} '
    + f'{expr("classappend", "row['position'] <= 3 ? 'leader-' + row['position'] : null")}>'
    + f'<td class="rank-position" {expr("text", "row['position']")}></td>'
    + '<th scope="row"><div class="heading"><span class="rank-art-slot">' + market_icon("row['iconUrl']") + '</span>'
    + f'<strong {expr("text", "row['name']")}></strong></div></th>'
    + f'<td {expr("classappend", "highlightedMetric == firstMetric ? 'rank-active' : null")}>{platinum_price("row['firstPrice'] ?: '—'")}</td>'
    + f'<td {expr("classappend", "highlightedMetric == secondMetric ? 'rank-active' : null")}>{platinum_price("row['secondPrice'] ?: '—'")}</td>'
    + f'<td class="rank-active" {expr("if", "showVolume == true")} {expr("text", "row['volume']")}></td></tr></tbody></table>')
rank_help = ('<aside class="rank-guide">'
    + p("'分类　步枪 / 霰弹 / 手枪 / 近战 / 空战　　筛选　新 / 七日 / 反 / 页码'", on="riven == true")
    + p("'分类　综合 / 战甲 / 武器 / 武器P / 赋能 / P卡 / MOD / 紫卡'", on="riven != true")
    + p("'筛选　今日 / 七日　加权 / 最低 / 成交量　满级 / 0级　反 / 页码'", on="riven != true")
    + '</aside>')
add('warframe-ranking', '市场排行', rank_table + p("notice", 'rank-note muted') + rank_help, subtitle='title',
    tag="sortLabel",
    usage_in_header=True, style=usage_header_style + """
.rank-guide { border-top: 1px solid var(--line); margin-top: 6px; padding: 6px 4px 0; }
.rank-guide p { font-size: 16px; line-height: 1.55; color: var(--muted); }
.equipment-ranking { border-collapse: separate; border-spacing: 0; background: var(--card); border-radius: 12px;
  overflow: hidden; box-shadow: var(--raised); line-height: 1.22; }
.equipment-ranking .rank-number { width: 50px; }
.equipment-ranking .rank-price { width: clamp(88px, 19vw, 150px); }
.equipment-ranking .rank-volume { width: clamp(69px, 14vw, 116px); }
.equipment-ranking :is(th, td) { padding: 4px 9px; }
.equipment-ranking thead th { background: var(--tint); font-size: 16px; white-space: nowrap; }
.equipment-ranking thead th:nth-child(n+3), .equipment-ranking td { text-align: end; }
.equipment-ranking .rank-position { text-align: center; font-variant-numeric: tabular-nums; }
.equipment-ranking tbody th { color: var(--text); font-size: 20px; }
.equipment-ranking tbody td { font-size: 20px; font-weight: 660; white-space: nowrap; font-variant-numeric: tabular-nums; }
.equipment-ranking tbody .rank-active { color: var(--on-primary); font-weight: 800; }
.equipment-ranking :is(.rank-art-slot, .art) { display: flex; width: 32px; height: 32px; flex: none; }
.equipment-ranking .heading { gap: 7px; }
.equipment-ranking tr.rank-group th { padding-block: 5px; background: var(--tint); color: var(--on-primary);
  font-size: 17px; border-bottom: 1px solid var(--line); }
.equipment-ranking .leader-1 { background: color-mix(in srgb, #efb83f 24%, var(--card)); }
.equipment-ranking .leader-2 { background: color-mix(in srgb, #529bb0 20%, var(--card)); }
.equipment-ranking .leader-3 { background: color-mix(in srgb, #d06864 18%, var(--card)); }
.equipment-ranking .leader-1 .rank-position { color: #765113; }
.equipment-ranking .leader-2 .rank-position { color: #245e72; }
.equipment-ranking .leader-3 .rank-position { color: #85392f; }
.rank-note { font-size: 15px; }
main:has(.riven-prices) .hero { --command-accent: #633d88; --command-highlight: #c69be6; }
@media (min-width: 720px) {
  .hero.hero-with-usage { grid-template-columns: minmax(222px, .96fr) minmax(0, 1.3fr) auto !important; }
  .hero.hero-with-usage > .heading { grid-area: 1 / 1; }
  .hero.hero-with-usage > .command-usage { grid-area: 1 / 2 !important; justify-self: end !important; margin: 0 !important; }
  .hero.hero-with-usage > .chip { grid-area: 1 / 3 !important; }
}
@media (max-width: 530px) {
  .equipment-ranking :is(th, td) { padding-inline: 5px; }
  .equipment-ranking .rank-number { width: 38px; }
  .equipment-ranking :is(tbody th, tbody td) { font-size: 17px; }
  .equipment-ranking thead th { font-size: 14px; }
  .equipment-ranking .currency-icon { width: 16px; height: 16px; }
}
""")
add('warframe-ranking', '价格排行 · 使用说明', usage, 'usage')


def usage_card(code, title, examples):
    """命令语法沿用插件的空参说明，示例随对应主题的用法模板一起维护。"""
    rows = ''.join(f'<div><dt>{escape(action)}</dt><dd>{escape(example)}</dd></div>'
                   for action, example in examples)
    add(code, title + ' · 使用说明', '<article class="card usage-guide">'
        + p("#ctx.getVariable('使用说明')", 'usage') + f'<dl>{rows}</dl></article>',
        'usage', usage_in_body=True, style="""
.usage-guide .usage { font-size: 20px; font-weight: 550; margin-bottom: 10px; }
.usage-guide dl { display: grid; grid-template-columns: minmax(0, 1fr); gap: 0; }
.usage-guide dl > div { display: grid; grid-template-columns: minmax(125px, 22%) minmax(0, 1fr); gap: 10px; align-items: baseline;
  border-top: 1px solid var(--line); padding: 9px 2px; }
.usage-guide dt { font-size: 17px; }
.usage-guide dd { margin: 0; min-width: 0; overflow-wrap: anywhere; font-weight: 650; color: var(--primary); }
@media (max-width: 480px) {
  .usage-guide dl > div { grid-template-columns: minmax(0, 1fr); gap: 2px; }
}
""")


usage_card('bind', 'QQ 绑定', [
    ('申请绑定', '绑定 123456789'),
    ('号码格式', '换成自己的 QQ 号，只填 5 至 20 位数字'),
])
usage_card('wiki', 'Wiki 查询', [
    ('搜索页面', 'wk 暗影福马'),
    ('优先显示第 2 项', 'wk 暗影福马 2'),
    ('从下组开始', '有更多候选时输入 wk 暗影福马 6'),
])
usage_card('forum-loadout', 'Warframe 配装', [
    ('多个关键词', 'wf配装 伯斯顿 暴击'),
    ('按标题查找', 'wf配装 标题:伯斯顿'),
    ('分类与标签组合', 'wf配装 分类:钓鱼攻略 标签:地球'),
])
usage_card('translation', '翻译查询', [
    ('中文', '翻译 福马'),
    ('英文', '翻译 Forma'),
    ('完整语言键', '翻译 /Lotus/Language/Game/Faction_GrineerUC'),
])
usage_card('market-lich', '玄骸拍卖', [
    ('按武器查找', '玄骸拍卖 赤毒布拉玛'),
    ('查看第 2 页', '玄骸拍卖 赤毒布拉玛 2'),
])
usage_card('market-batch-price', '批量查价', [
    ('多个物品', '查价 传说核心，Saryn Prime 蓝图'),
    ('发送截图', '附上物品截图并输入「查价」'),
    ('引用截图', '引用原图，发送「查价」'),
])
usage_card('riven-price-trend', '紫卡价格走势', [
    ('近七日低价挂牌', '走势 伯斯顿'),
    ('完整命令', '紫卡价格走势 翁'),
])
usage_card('riven-analyse', '紫卡分析', [
    ('直接发图', '发送「紫卡分析」并附完整截图'),
    ('引用图片', '引用原图，发送「紫卡分析」'),
    ('输入卡面文字', '紫卡分析 伯斯顿 +99.7% 多重射击 +105.2% 火焰伤害'),
])
usage_card('market', '市场命令', [
    ('查询订单', 'wm 拉特昂'),
    ('查看卖家第 2 页', 'wm 卖家 拉特昂 2'),
    ('满级收购单', 'wm 买家 满级 次要·爆发'),
    ('选择平台', 'wm ps4 拉特昂'),
    ('近 48 小时走势', '商品走势 48H 拉特昂'),
    ('近 90 天走势', '商品走势 满级 次要·爆发 90天'),
])
usage_card('market-riven', '紫卡市场', [
    ('查询武器', 'zk 伯斯顿'),
    ('多重射击，第 2 页', 'zk 多重 野猪 2'),
    ('任意负面', 'zk 翁 攻速 爆伤 范围 负任意'),
    ('指定负面', 'zk 伯斯顿 多重 爆伤 负变焦'),
    ('三正一负', 'zk 伯斯顿 弱点伤害 多重 爆伤 有负'),
])
usage_card('riven-splice', '紫卡融合', [
    ('三正一负 · 默认', 'rh 宝拉'),
    ('三正无负', 'rh 宝拉 3+0'),
    ('两正一负', 'rh 宝拉 2+1'),
    ('两正无负', 'rh 宝拉 2+0'),
])

examples = h("row['label']") + p("row['example']", 'chip') + p("row['description']")
for code, title in [('subscribe','订阅'), ('unsubscribe','取消订阅')]:
    add(code, title + ' · 使用说明', notice('usage')
        + section('群聊示例', records('chatExamples', examples, layout='subscription-examples'))
        + section('管理端筛选', records('webExamples', examples, layout='subscription-examples'),
            'webExamples != null and !webExamples.isEmpty()'),
        'usage', style=dense_header_style + """
.subscription-examples > .record-row { display: grid; align-items: baseline; gap: 3px 9px; padding: 6px 0;
  grid-template-columns: minmax(0, .75fr) minmax(0, 1.15fr) minmax(0, 2.1fr); }
.subscription-examples h2 { font-size: 19px; }
.subscription-examples .chip { justify-self: start; }
.subscription-examples p { font-size: 16px; }
@media (max-width: 600px) {
  .subscription-examples > .record-row { grid-template-columns: minmax(0, 1fr) minmax(0, 1.4fr); }
  .subscription-examples .record-row > p:last-child { grid-column: 1 / -1; }
}
""")

notification_details = (f'<div class="inline-metadata"><span {expr("each", "field : row[\'details\']")}>'
    + f'<small {expr("text", "field.key")}></small><strong {expr("text", "field.value")}></strong></span></div>')
notification_event = ('<div class="heading notification-topic">'
    + command_title_icon(condition='pos.first') + h("row['topic']", 2) + '</div>'
    + p("row['event']", 'muted', "row['topic'] != row['event']") + notification_details)
add('subscribe', '订阅提醒', records('items', notification_event, layout='notification-grid'), 'notification',
    show_heading=False,
    style="""
.notification-grid > .record-row { display: grid; align-items: baseline; gap: 4px 9px; padding: 7px 0;
  grid-template-columns: minmax(100px, .7fr) minmax(0, 1.15fr) minmax(0, 2.15fr); }
.notification-grid h2 { font-size: 20px; }
.notification-topic { gap: 6px; }
.notification-topic .command-icon { width: 25px; height: 25px; }
.notification-grid .inline-metadata { grid-column: 3; }
.notification-grid .inline-metadata { justify-content: start; font-size: 17px; }
@media (max-width: 600px) {
  .notification-grid > .record-row { grid-template-columns: minmax(0, 1fr); }
  .notification-grid .inline-metadata { grid-column: auto; }
}
""")


def document(card_scene):
    """生成单个默认场景，供主题安装和增量共用。"""
    css = f'{CSS}\n{card_scene.style}' if card_scene.style else CSS
    return card_scene.html('material-3', css)


def statements(scene_keys, previous_documents=None):
    """按需安装默认场景，或只刷新内容与既有版本相符的已启用模板。"""
    rows = []
    for code, scene in sorted(scene_keys):
        card_scene = SCENES[(code, scene)]
        html = document(card_scene)
        title = card_scene.title
        assert '$md3$' not in html
        rows.append(f"    ('{code}', '{scene}', '{title.replace(chr(39), chr(39) * 2)}', $md3$\n{html}\n$md3$)")
    seed = ',\n'.join(rows)
    seed_sql = f"""CREATE TEMP TABLE nnm_material_seed (
    command_code text NOT NULL,
    scene text NOT NULL,
    name text NOT NULL,
    html text NOT NULL,
    PRIMARY KEY (command_code, scene)
) ON COMMIT DROP;

INSERT INTO pg_temp.nnm_material_seed (command_code, scene, name, html) VALUES
{seed};
"""
    if previous_documents is not None:
        previous_rows = ',\n'.join(
            f"    ('{code}', '{scene}', '{md5(previous_documents[(code, scene)].encode('utf-8')).hexdigest()}')"
            for code, scene in sorted(scene_keys))
        return seed_sql + f"""
-- 核对上一版本的默认 HTML。跳过手工修改的模板，也不改变各场景当前启用状态。
WITH previous (command_code, scene, html_digest) AS (
    VALUES
{previous_rows}
)
UPDATE nnmbot.bot_command_template template
SET html_content = seed.html, updated_at = CURRENT_TIMESTAMP
FROM pg_temp.nnm_material_seed seed
JOIN previous ON previous.command_code = seed.command_code AND previous.scene = seed.scene
JOIN nnmbot.bot_command command ON command.code = seed.command_code
WHERE template.theme_id = 1 AND template.command_id = command.id AND template.scene = seed.scene
    AND template.template_code = 'md3-' || seed.command_code || '-' || seed.scene
    AND template.enabled AND md5(btrim(template.html_content, chr(10) || chr(13))) = previous.html_digest;
"""
    return "-- 切换主题 ID 1 的默认命令模板，原模板保留在管理端。\n" + seed_sql + """

-- 缺少已发布命令或默认主题时整体回滚，避免只替换部分场景。
DO $check$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM nnmbot.bot_template_theme WHERE id = 1)
       OR EXISTS (
           SELECT 1 FROM pg_temp.nnm_material_seed seed
           LEFT JOIN nnmbot.bot_command command ON command.code = seed.command_code
           WHERE command.id IS NULL
       ) THEN
        RAISE EXCEPTION '默认主题或命令种子不完整，无法安装 Material Design 3 模板';
    END IF;
END;
$check$;

UPDATE nnmbot.bot_command_template template
SET enabled = false, updated_at = CURRENT_TIMESTAMP
FROM pg_temp.nnm_material_seed seed
JOIN nnmbot.bot_command command ON command.code = seed.command_code
WHERE template.theme_id = 1 AND template.command_id = command.id AND template.scene = seed.scene
    AND template.enabled AND template.template_code <> 'md3-' || seed.command_code || '-' || seed.scene;

INSERT INTO nnmbot.bot_command_template (theme_id, template_code, name, command_id, scene, html_content, enabled)
SELECT 1, 'md3-' || seed.command_code || '-' || seed.scene, seed.name, command.id, seed.scene, seed.html, true
FROM pg_temp.nnm_material_seed seed
JOIN nnmbot.bot_command command ON command.code = seed.command_code
ON CONFLICT (theme_id, template_code) DO UPDATE
SET name = EXCLUDED.name, command_id = EXCLUDED.command_id, scene = EXCLUDED.scene,
    html_content = EXCLUDED.html_content, enabled = EXCLUDED.enabled, updated_at = CURRENT_TIMESTAMP;
"""
