#!/usr/bin/env python3
"""Print only matched, verified before/after timings from measure_startup.py."""
import argparse
import csv
import json
from pathlib import Path
import sys

from measure_startup import FIXTURES

TIMES = ('java_ms', 'geyser_ms', 'tick_end_ms', 'usable_ms', 'java_to_geyser_ms', 'first_tick_us',
         'lag_ms', 'prepare_ms', 'registry_ms', 'conversion_ms', 'wait_ms', 'client_ms', 'transfer_ms',
         'decoded_ms', 'pass_ms',
         'attempted', 'registered', 'chunks', 'bytes', 'assertions')


def load(path):
    return json.loads(path.read_text())


def valid(row, cpus, mode, fixture=FIXTURES['fabric']):
    cold = mode == 'record'
    expected = {'0': [0], '0-3': [0, 1, 2, 3]}[cpus]
    milestones = [row[k] for k in ('java_ms', 'geyser_ms', 'tick_end_ms', 'client_ms', 'transfer_ms',
                                    'decoded_ms', 'usable_ms', 'pass_ms')]
    return (row['exit'] == 0 and row['processors'] == len(expected) and row['affinity'] == expected
            and row['assertions'] > 0 and row['registered'] == fixture.packs and row['attempted'] == (fixture.packs if cold else 0)
            and row['chunks'] == (fixture.chunks if cold else 0) and (row['bytes'] > 0 if cold else row['bytes'] == 0)
            and row['java_to_geyser_ms'] == row['geyser_ms'] - row['java_ms']
            and milestones == sorted(milestones) and row['first_tick_us'] > 0)


def comparison(left, right, inputs, mode):
    files = [root / mode / 'verified.json' for root in (left, right)]
    if not all(path.is_file() for path in files):
        return None
    try:
        a, b = map(load, files)
        fixture = FIXTURES[inputs.get('loader', 'fabric')]
        if not all(valid(row, inputs['cpus'], mode, fixture) for row in (a, b)) or a['assertions'] != b['assertions']:
            return None
    except (KeyError, TypeError, ValueError):
        return None
    return a, b


def compare(pairs, modes):
    baseline = None
    seen = set()
    for number, pair in enumerate(pairs, 1):
        roots = [Path(p).resolve() for p in pair]
        if any(p in seen for p in roots) or roots[0] == roots[1]:
            raise ValueError('Each run can occur in just one pair')
        seen.update(roots)
        if not all((p / 'inputs.json').is_file() for p in roots):
            print(f'Excluded pair {number}, missing inputs', file=sys.stderr)
            continue
        try:
            a, b = [load(p / 'inputs.json') for p in roots]
            builds = (a.pop('jar'), b.pop('jar'))
            for manifest in (a, b):
                if not all(manifest.get(k) for k in ('base', 'world', 'vanilla', 'qa', 'cpus', 'flags', 'java')):
                    raise ValueError('Incomplete input manifest')
        except (AttributeError, KeyError, TypeError, ValueError):
            print(f'Excluded pair {number}, invalid inputs', file=sys.stderr)
            continue
        if a != b or builds[0] == builds[1] or (baseline and baseline != (a, builds)):
            print(f'Excluded pair {number}, unmatched inputs', file=sys.stderr)
            continue
        for mode in modes:
            rows = comparison(*roots, a, mode)
            if not rows:
                print(f'Excluded pair {number} {mode}, incomplete or failed', file=sys.stderr)
                continue
            baseline = (a, builds)
            for arm, row in zip(('before', 'after'), rows):
                yield [number, mode, arm, *(row.get(k, '') for k in TIMES)]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--pair', nargs=2, metavar=('BEFORE', 'AFTER'), action='append', required=True)
    parser.add_argument('--mode', choices=['record', 'replay'])
    args = parser.parse_args()
    pairs = list(compare(args.pair, [args.mode] if args.mode else ['record', 'replay']))
    if not pairs:
        parser.exit(1, 'No comparable timings\n')
    writer = csv.writer(sys.stdout, lineterminator='\n')
    writer.writerow(['pair', 'mode', 'arm', *TIMES])
    writer.writerows(pairs)
