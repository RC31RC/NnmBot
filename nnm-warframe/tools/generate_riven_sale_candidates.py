#!/usr/bin/env python3
"""Generate bundled sale candidates from the Good Rolls for Selling workbook and NNM JSON exports."""

import argparse
import gzip
import json
import re
from collections import defaultdict
from pathlib import Path

from openpyxl import load_workbook


STAT_CODES = {
    'AEFF': 'ammo_efficiency', 'AS': 'fire_rate_/_attack_speed', 'CC': 'critical_chance',
    'CD': 'critical_damage', 'CORRO': 'corrosive', 'DMG': 'base_damage_/_melee_damage',
    'DTC': 'damage_vs_corpus', 'DTG': 'damage_vs_grineer', 'DTI': 'damage_vs_infested',
    'DTO': 'damage_to_orokin', 'DTS': 'damage_to_scaldra', 'DTT': 'damage_to_techrot',
    'ELEC': 'electric_damage', 'FR': 'fire_rate_/_attack_speed', 'HEAT': 'heat_damage',
    'MAG': 'magazine_capacity', 'MS': 'multishot', 'PFS': 'projectile_speed', 'PT': 'punch_through',
    'RANGE': 'range', 'RLS': 'reload_speed', 'SC': 'status_chance', 'SDMG': 'status_damage',
    'TOX': 'toxin_damage', 'VIRAL': 'viral', 'WEAKDMG': 'weak_point_damage',
    'IC': 'combo_duration', 'SLASH': 'slash_damage', 'COLD': 'cold_damage', 'GAS': 'gas',
    'BLAST': 'blast', 'RADIATION': 'radiation', 'MAGNETIC': 'magnetic',
}


def read_json(path):
    with gzip.open(path, 'rt', encoding='utf-8') as source:
        return json.load(source)


def key(value):
    return re.sub(r'[^a-z0-9]', '', (value or '').lower().replace('&', 'and'))


def candidates(workbook, dataset):
    weapons = read_json(dataset / 'upgrades/riven-weapons.json.gz')['weapons']
    attributes = read_json(dataset / 'upgrades/riven-attributes.json.gz')
    codes = {row['slug'] for row in attributes if row.get('slug') and not row.get('search_only')}
    slugs_by_name = defaultdict(set)
    for weapon in weapons:
        for market in weapon.get('marketListings') or []:
            slug = market.get('slug')
            if not slug or not re.fullmatch(r'[a-z0-9_]+', slug):
                continue
            for name in (slug, market.get('nameEn'), weapon.get('nameEn')):
                if key(name):
                    slugs_by_name[key(name)].add(slug)
    hints = defaultdict(set)
    unresolved = set()
    for sheet in ('primary', 'secondary', 'melee'):
        for row in workbook[sheet].iter_rows(min_row=2, min_col=1, max_col=2, values_only=True):
            name, positive = row
            if not isinstance(name, str) or not isinstance(positive, str):
                continue
            matches = slugs_by_name[key(name)]
            if len(matches) != 1:
                unresolved.add(name)
                continue
            tokens = re.findall(r'[A-Z][A-Z0-9]*', positive.split('(NOTE', 1)[0].upper())
            hints[next(iter(matches))].update(STAT_CODES[token] for token in tokens if STAT_CODES.get(token) in codes)
    return {slug: terms for slug, terms in hints.items() if terms}, unresolved


def render(hints):
    rows = [
        f"    {json.dumps(slug)}: {json.dumps(sorted(codes), ensure_ascii=False)}"
        for slug, codes in sorted(hints.items())
    ]
    return '{\n  "source": "44bananas Good Rolls for Selling",\n  "weapons": {\n' + ',\n'.join(rows) + '\n  }\n}\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('workbook', type=Path)
    parser.add_argument('dataset', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    workbook = load_workbook(args.workbook, read_only=True, data_only=True)
    try:
        hints, unresolved = candidates(workbook, args.dataset)
    finally:
        workbook.close()
    if not hints:
        parser.error('No verified candidates found')
    args.output.write_text(render(hints), encoding='utf-8')
    print(f'{len(hints)} families, {sum(map(len, hints.values()))} candidates')
    if unresolved:
        print('Unresolved weapon names:', ', '.join(sorted(unresolved)))


if __name__ == '__main__':
    main()
