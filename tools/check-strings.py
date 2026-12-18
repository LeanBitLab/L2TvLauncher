#!/usr/bin/env python3
"""Checks string resources: unused strings, untranslated strings, stale or malformed translations.
Usage: check-strings.py [--show LANG]   (--show prints the English text of what LANG still lacks)
Exit 1 if anything is wrong. A string marked translatable="false" is exempt from translation."""
import glob, os, re, subprocess, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
RES = f'{ROOT}/app/src/main/res'
ENTRY = re.compile(r'<string name="(\w+)"([^>]*)>(.*?)</string>', re.S)
FORMAT = re.compile(r'%(?:\d\$)?[sd]')


def read(path):
    return {m[0]: (m[1], m[2]) for m in ENTRY.findall(open(path, encoding='utf-8').read())}


base = read(f'{RES}/values/strings.xml')
translatable = {n: v for n, (a, v) in base.items() if 'translatable="false"' not in a}
problems = []

sources = subprocess.run(['grep', '-rhoE', r'R\.string\.\w+|@string/\w+', f'{ROOT}/app/src/main'],
                         capture_output=True, text=True).stdout.split()
used = {re.split(r'[./]', s)[-1] for s in sources}
problems += [f'unused string: {n}' for n in base if n not in used]

locales = {os.path.basename(os.path.dirname(f)): read(f) for f in sorted(glob.glob(f'{RES}/values-*/strings.xml'))}
show = sys.argv[sys.argv.index('--show') + 1] if '--show' in sys.argv else None
for loc, strings in locales.items():
    missing = [n for n in translatable if n not in strings]
    if loc == f'values-{show}':
        print('\n'.join(f'{n}\t{translatable[n]}' for n in missing))
    elif missing:
        problems.append(f'{loc}: {len(missing)} untranslated ({", ".join(missing[:6])}{"..." if len(missing) > 6 else ""})')
    problems += [f'{loc}: stale string {n}' for n in strings if n not in translatable]
    for n, (_, text) in strings.items():
        if n in translatable and sorted(FORMAT.findall(text)) != sorted(FORMAT.findall(translatable[n])):
            problems.append(f'{loc}: {n} has different placeholders than English')

if show is None:
    print('\n'.join(problems) or 'strings ok')
    sys.exit(1 if problems else 0)
