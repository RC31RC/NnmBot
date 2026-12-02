#!/usr/bin/env python3
"""紫卡分析原型。默认用野猪截图的卡面观测值；--live 附加实时市场和 WFSim。"""
import argparse
from collections import Counter
import gzip
import json
import math
from pathlib import Path
import subprocess
from urllib.parse import urlencode

DATA = Path(__file__).resolve().parents[2] / 'warframe-datasource-nnm/data/latest'
FACTORS = {(2, 0): (.99, 0), (3, 0): (.75, 0), (2, 1): (1.2375, .495), (3, 1): (.9375, .75)}
GRADE_BANDS = ((.095, 'S'), (.075, 'A+'), (.055, 'A'), (.035, 'A-'), (.015, 'B+'),
               (-.01, 'B'), (-.03, 'B-'), (-.06, 'C+'), (-.08, 'C'), (-.10, 'C-'))
DAMAGE = 'base_damage_/_melee_damage'
SPEED = 'fire_rate_/_attack_speed'
# DE 44.1.0 的配方，使用本项目官方属性编码。
RECIPES = [
    ('gun', DAMAGE, 'zoom', 'weak_point_damage'),
    ('gun', DAMAGE, 'multishot', 'weak_point_damage'),
    ('gun', 'critical_chance', 'zoom', 'weak_point_critical_chance'),
    ('gun', 'critical_chance', 'multishot', 'weak_point_critical_chance'),
    ('gun', 'magazine_capacity', 'reload_speed', 'ammo_efficiency'),
    ('gun', 'recoil', 'ammo_maximum', 'ammo_efficiency'),
    ('gun', 'ammo_maximum', 'reload_speed', 'magazine_reloaded_s_when_holstered'),
    ('gun', 'ammo_maximum', 'magazine_capacity', 'magazine_reloaded_s_when_holstered'),
    ('any', DAMAGE, 'status_chance', 'status_damage'),
    ('melee', 'channeling_efficiency', 'chance_to_gain_extra_combo_count', 'melee_damage_on_heavy_attack'),
    ('melee', 'channeling_efficiency', 'combo_duration', 'heavy_attack_wind_up_speed'),
    ('melee', SPEED, 'range', 'parry_angle'),
    ('melee', DAMAGE, SPEED, 'slam_attack_damage'),
    ('any', 'toxin_damage', 'heat_damage', 'gas'),
    ('any', 'toxin_damage', 'electric_damage', 'corrosive'),
    ('any', 'toxin_damage', 'cold_damage', 'viral'),
    ('any', 'heat_damage', 'electric_damage', 'radiation'),
    ('any', 'heat_damage', 'cold_damage', 'blast'),
    ('any', 'electric_damage', 'cold_damage', 'magnetic'),
    ('any', 'damage_vs_corpus', 'damage_vs_grineer', 'damage_to_orokin'),
    ('any', 'damage_vs_corpus', 'damage_vs_infested', 'damage_to_techrot'),
    ('any', 'damage_vs_infested', 'damage_vs_grineer', 'damage_to_scaldra'),
]
WFSIM_CODES = {
    DAMAGE: 'damage', SPEED: 'fire_rate', 'toxin_damage': 'toxin', 'heat_damage': 'heat',
    'melee:' + SPEED: 'attack_speed',
    'cold_damage': 'cold', 'electric_damage': 'electricity', 'impact_damage': 'impact',
    'slash_damage': 'slash', 'puncture_damage': 'puncture', 'recoil': 'weapon_recoil',
    'magazine_reloaded_s_when_holstered': 'reload_while_holstered',
    'damage_vs_corpus': 'damage_to_corpus', 'damage_vs_grineer': 'damage_to_grineer',
    'damage_vs_infested': 'damage_to_infested',
}
EXAMPLE = ['multishot=142.8', 'ammo_efficiency=53.1', 'toxin_damage=101.1', 'impact_damage=-105.7']


def read(data, name):
    with gzip.open(data / (name + '.json.gz'), 'rt') as src:
        return json.load(src)


def sql_mappings():
    rows = [(kind, *sorted((a, b)), result) for kind, a, b, result in RECIPES]
    print('INSERT INTO nnmbot.wf_community_riven_splice')
    print('    (record_key, weapon_family, first_attribute, second_attribute, result_attribute, updated_at, version) VALUES')
    print(',\n'.join(f"    ('{kind}:{a}+{b}', '{kind}', '{a}', '{b}', '{result}', CURRENT_TIMESTAMP, 0)"
                    for kind, a, b, result in rows))
    print('ON CONFLICT (record_key) DO NOTHING;')


def rating(value, center, negative, neutral=0):
    lower, upper = sorted((neutral + .9 * center, neutral + 1.1 * center))
    signed = (abs(value - neutral) / abs(center) - 1) * (-1 if negative else 1)
    position = max(0, min(1, (signed + .1) / .2))
    return {'lower': round(lower, 3), 'upper': round(upper, 3), 'deviationPercent': round(signed * 100, 2),
            'position': round(position, 4), 'grade': next((label for minimum, label in GRADE_BANDS if signed + 1e-9 >= minimum), 'C-')}


def build(args):
    weapons = {w['uniqueName']: w for w in read(args.data, 'equipment/weapons')}
    rivens = {w['uniqueName']: w for w in read(args.data, 'upgrades/riven-weapons')['weapons']}
    exact = [w for w in rivens.values() if args.weapon.casefold() in
             {str(w.get(key)).casefold() for key in ('nameEn', 'nameZh', 'uniqueName')}]
    if len(exact) != 1:
        raise ValueError('武器需要唯一匹配，请使用官方全名')
    selected = exact[0]

    def family(key):
        visited = set()
        while key in rivens and key not in visited:
            visited.add(key)
            parent = weapons.get(key, {}).get('parentName')
            if parent not in rivens:
                return key
            key = parent
        return None

    family_key = family(selected['uniqueName'])
    family_weapons = [w for key, w in rivens.items() if family_key and family(key) == family_key]
    identity = [m for w in family_weapons for m in w['marketListings']]
    classes = {(m['slug'], m['rivenType']) for m in identity}
    if len(classes) != 1:
        raise ValueError('官方武器族无唯一对应的市场紫卡分类')
    slug, kind = classes.pop()
    defs = {w['slug']: w for w in read(args.data, 'upgrades/riven-attributes')}
    category = next(w for w in read(args.data, 'upgrades/riven-definitions')
                    if w['nameEn'].casefold() == kind + ' riven mod')
    class_path = category['uniqueName']
    values = dict((code, float(value)) for code, value in (pair.split('=', 1) for pair in args.attr))
    if len(values) != len(args.attr) or any(code not in defs or not math.isfinite(value)
                                           for code, value in values.items()):
        raise ValueError('词条应为唯一的官方编码和有限数值')

    def neutral(code):
        return 1 if defs[code].get('units') == 'multiply' else 0

    negative = {code: bool(defs[code].get('negativeOnly')) or
                 ((value < neutral(code)) != bool(defs[code].get('positiveIsNegative')))
                 for code, value in values.items()}
    shape = (len(values) - sum(negative.values()), sum(negative.values()))
    factors = FACTORS.get(shape)
    disposition = selected['disposition']

    def base(code):
        rows = [row for row in defs[code]['officialEntries'] if row['rivenUniqueName'] == class_path]
        if not rows:
            def pair(row, left, right):
                return ((row.get(left) or '').lower(), (row.get(right) or '').lower())
            key = pair(defs[code], 'prefix', 'suffix')
            if all(key) and sum(pair(row, 'prefix', 'suffix') == key and not row.get('searchOnly')
                                for row in defs.values()) == 1:
                rows = [row for row in category['upgradeEntries'] if pair(row, 'prefixTag', 'suffixTag') == key]
        if len(rows) != 1 or not rows[0]['upgradeValues'] or code == 'parry_angle':
            return None
        unit = defs[code].get('units') or 'scalar'
        factor = 100 if unit == 'percent' else 1
        return abs(rows[0]['upgradeValues'][0]['value']) * 10 * (args.rank + 1) * disposition * factor

    def name(code):
        return defs[code].get('effectZh') or defs[code].get('effect') or code

    lines, fusions, paired = [], [], set()
    for code, value in values.items():
        is_negative = negative[code]
        unit = defs[code].get('units') or 'scalar'
        baseline = neutral(code)
        reference = base(code)
        grade = None
        if factors and reference:
            direction = -1 if value < baseline else 1
            grade = rating(value, direction * reference * factors[is_negative], is_negative, baseline)
        lines.append({'code': code, 'name': name(code), 'value': value, 'unit': unit,
                      'negative': is_negative, 'grade': grade})
    for code, value in sorted(values.items(), key=lambda row: negative[row[0]]):
        reference = base(code)
        baseline = neutral(code)
        for scope, left, right, out in RECIPES:
            if code not in (left, right) or scope not in ('any', 'melee' if kind in ('melee', 'zaw') else 'gun'):
                continue
            target = base(out)
            partner = right if code == left else left
            on_card = partner in values and not (negative[code] and negative[partner])
            recipe = (scope, left, right, out)
            if not target or (on_card and recipe in paired):
                continue
            if on_card:
                paired.add(recipe)
            target_unit = defs[out].get('units') or 'scalar'
            guess = None
            if factors and reference and not negative[code]:
                delta = abs(value - baseline) / (reference * factors[0]) - 1
                if abs(delta) <= .102:
                    guess = neutral(out) + abs(value - baseline) * target / reference
            fusions.append({'source': name(code), 'partner': name(partner), 'target': name(out),
                            'partnerOnCard': on_card, 'estimatedValue': None if guess is None else round(guess, 2),
                            'unit': target_unit})
    result = {'weapon': selected['nameZh'], 'weaponEn': selected['nameEn'], 'marketSlug': slug,
              'disposition': disposition, 'type': kind, 'referenceRank': args.rank, 'masteryRank': args.mastery,
              'shape': f'{shape[0]}+{shape[1]}-',
              'attributes': lines, 'compatibleWeapons': [{k: w[k] for k in ('nameEn', 'nameZh', 'iconUrl')}
                                                         for w in family_weapons],
              'splicePreview': {'method': '单词条保留相对浮动的估算', 'rows': fusions}}
    if args.live:
        for key, loader in (('market', lambda: market(slug, args, shape, name)),
                            ('dps', lambda: dps(selected['nameEn'], kind, values, negative))):
            try:
                result[key] = loader()
            except (subprocess.CalledProcessError, TimeoutError, ValueError, KeyError) as error:
                result[key] = {'state': 'unavailable', 'reason': type(error).__name__}
    return result


def request(url, payload=None):
    cmd = ['curl', '-fsS', '--max-time', '8', '-A', 'NnmBot/1.0', '-H', 'Platform: pc']
    if payload is not None:
        cmd += ['-H', 'Content-Type: application/json', '-H', 'Accept: application/json, text/event-stream',
                '--data', json.dumps(payload)]
    raw = subprocess.run([*cmd, url], check=True, text=True, capture_output=True).stdout
    return json.loads(next((line[6:] for line in raw.splitlines() if line.startswith('data: ')), raw))


def market(slug, args, shape, name):
    def listings(sort, positives=()):
        params = {'type': 'riven', 'weapon_url_name': slug, 'buyout_policy': 'direct', 'sort_by': sort,
                  'polarity': 'any', 'negative_stats': 'has' if shape[1] else 'none'}
        if positives:
            params['positive_stats'] = ','.join(positives)
        raw = request('https://api.warframe.market/v1/auctions/search?' + urlencode(params))['payload']['auctions']
        accepted = {}
        for row in raw:
            item = row['item']
            if (row['closed'] or row['private'] or not row['visible'] or not row['is_direct_sell']
                    or not row['buyout_price'] or row['owner']['status'] not in ('online', 'ingame')
                    or item['weapon_url_name'] != slug):
                continue
            signs = {a['url_name']: a['positive'] for a in item['attributes']}
            pos = frozenset(k for k, v in signs.items() if v)
            neg = frozenset(k for k, v in signs.items() if not v)
            if (len(pos), len(neg)) == shape:
                accepted[row['id']] = (row['buyout_price'], pos, neg, item['mod_rank'])
        return list(accepted.values()), len(raw)

    rows, returned = listings('price_desc')
    sample = sorted(rows, key=lambda row: -row[0])[:args.sample]
    def quantile(prices, fraction):
        i = (len(prices) - 1) * fraction
        lo = int(i)
        return prices[lo] + (prices[min(lo + 1, len(prices) - 1)] - prices[lo]) * (i - lo)

    def rank(index):
        if not sample:
            return []
        counts = Counter(code for row in sample for code in row[index])
        sorted_prices = sorted(row[0] for row in sample)
        cutoffs = [quantile(sorted_prices, fraction) for fraction in (.2, .4, .6, .8)]
        weights = [1 + sum(row[0] > cutoff for cutoff in cutoffs) for row in sample]
        weighted = Counter()
        for row, weight in zip(sample, weights):
            for code in row[index]:
                weighted[code] += weight
        return [{'code': code, 'name': name(code), 'count': counts[code],
                 'sharePercent': counts[code] * 100 / len(sample),
                 'weightedSharePercent': weighted[code] * 100 / sum(weights)}
                for code in sorted(counts, key=lambda code: (-weighted[code], -counts[code], code))[:5]]
    return {'platform': 'pc', 'shape': list(shape), 'sampleSize': len(sample), 'returned': returned,
            'positive': rank(1), 'negative': rank(2)}


def dps(weapon, kind, values, negative):
    def tool(tool_name, arguments):
        envelope = request('https://mcp.wfsim.app/mcp', {'jsonrpc': '2.0', 'id': 1, 'method': 'tools/call',
                            'params': {'name': tool_name, 'arguments': arguments}})['result']
        return envelope.get('structuredContent') or json.loads(envelope['content'][0]['text'])
    matches = [w for w in tool('builder_weapons_find', {'query': weapon, 'limit': 5})['rows']
               if w['name'].casefold() == weapon.casefold()]
    if len(matches) != 1:
        return {'state': 'weapon-unmatched'}
    def code(key):
        family = 'melee' if kind == 'zaw' else kind
        return WFSIM_CODES.get(f'{family}:{key}', WFSIM_CODES.get(key, key))

    buffs = sorted(code(k) for k in values if not negative[k])
    malus = next((code(k) for k in values if negative[k]), 'none')

    def board(exact):
        response = tool('builder_rivens_read', {'weapon': matches[0]['id'], 'ruler': 'standard_single_target',
            'mode': 'base', 'bonuses': buffs if exact else [],
            'malus': malus if exact or malus == 'none' else 'any', 'pooled': False})
        result = []
        for group in response.get('groups', []):
            free = float((group.get('riven_free') or {}).get('score', 0))
            if group['mode'] != 'base' or group['ruler_id'] != 'standard_single_target' or free <= 0:
                continue
            for row in group.get('rivens', []):
                positives = sorted(row['stat_ids']['bonuses'])
                negative_stat = row['stat_ids'].get('malus') or 'none'
                shared = len(set(positives) & set(buffs))
                if len(positives) != len(buffs) or (negative_stat == 'none') != (malus == 'none'):
                    continue
                if (exact and (positives != buffs or negative_stat != malus)) or (not exact and not shared):
                    continue
                score = float(row['score'])
                result.append({'benchmark': group.get('ruler'), 'mode': group['mode'], 'base': free, 'score': score,
                               'gainPercent': (score / free - 1) * 100, 'url': row.get('link'), 'bonuses': positives,
                               'malus': negative_stat, 'shared': shared, 'exact': exact})
        return sorted(result, key=lambda row: (-row['shared'], row['malus'] != malus, -row['gainPercent']))[:3]

    result = board(True) or board(False)
    return {'state': 'available' if result else 'no-comparable-board-sample', 'rows': result}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('weapon', nargs='?', default='野猪')
    parser.add_argument('--attr', action='append', help='官方词条编码=带符号卡面数值，可重复')
    parser.add_argument('--rank', type=int, choices=range(9), default=8)
    parser.add_argument('--mastery', type=int, help='实际卡面显示的使用段位')
    parser.add_argument('--sample', type=int, choices=range(1, 101), default=30)
    parser.add_argument('--data', type=Path, default=DATA)
    parser.add_argument('--live', action='store_true')
    parser.add_argument('--recipe-sql', action='store_true')
    args = parser.parse_args()
    if args.recipe_sql:
        sql_mappings()
        return
    if not args.attr:
        if args.weapon.casefold() not in ('boar', '野猪'):
            parser.error('其他武器需要至少一个 --attr')
        args.attr = EXAMPLE
        if args.mastery is None:
            args.mastery = 15
    print(json.dumps(build(args), ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
