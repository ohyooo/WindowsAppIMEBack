#!/usr/bin/env python3
"""Generate module translations and optionally compare with a locally supplied Windows App APK."""
import argparse
import csv
import html
import json
import pathlib
import re
import subprocess

root = pathlib.Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument('--catalog', type=pathlib.Path, default=root / 'i18n/windows-app.tsv')
parser.add_argument('--kotlin-output', type=pathlib.Path, default=root / 'build/generated')
parser.add_argument('--resource-output', type=pathlib.Path, default=root / 'build/generated-res')
parser.add_argument('--apk', type=pathlib.Path)
parser.add_argument('--aapt2', default='aapt2')
args = parser.parse_args()
with args.catalog.open(encoding='utf-8', newline='') as f:
    rows = dict((tag, (title, summary)) for tag, title, summary in csv.reader(f, delimiter='\t'))
assert len(rows) == 17 and 'en' in rows
if args.apk:
    dump = subprocess.check_output([args.aapt2, 'dump', 'resources', args.apk], text=True)
    found = {}
    active = None
    for line in dump.splitlines():
        m = re.search(r'\bresource 0x[0-9a-f]+ string/(\S+)', line)
        if m:
            active = m[1] if m[1] in ('use_scan_code', 'use_scan_code_content') else None
            if active:
                found[active] = set()
        elif line.lstrip().startswith('resource '):
            active = None
        elif active:
            m = re.match(r'\s*\(([^)]*)\)', line)
            if m:
                locale = m[1].replace('-r', '-') or 'en'
                found[active].add(locale)
    assert len(found) == 2 and all(x == set(rows) for x in found.values()), found
    print('Exact match to Windows App settings:', ', '.join(sorted(rows)))

path = args.kotlin_output / 'com/ohyooo/waimeback'
path.mkdir(parents=True, exist_ok=True)
def kotlin_string(value):
    return json.dumps(value, ensure_ascii=False).replace('$', r'\$')

elements = '\n'.join('        %s to listOf(%s, %s),' % tuple(
    kotlin_string(x) for x in (tag, *strings)) for tag, strings in rows.items())
(path / 'LocaleCatalog.kt').write_text('''package com.ohyooo.waimeback

internal object LocaleCatalog {
    val TEXT = mapOf(
%s
    )
}
''' % elements, encoding='utf-8')
for tag, (_, summary) in rows.items():
    qual = 'values' if tag == 'en' else 'values-' + tag.replace('-', '-r')
    dest = args.resource_output / qual
    dest.mkdir(parents=True, exist_ok=True)
    literal = html.escape(summary.replace("'", "\\'"), quote=False)
    (dest / 'module.xml').write_text(
        '<resources>\n    <string name="module_description">%s</string>\n</resources>\n' % literal, encoding='utf-8')
