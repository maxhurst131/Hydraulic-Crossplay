#!/usr/bin/env python3
"""Prepare a two-loader Hydraulic development kit from local production builds."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
KIT = 'Hydraulic-Crossplay-4-dev'
FILES = ['LICENSE', 'START-HERE.md', 'MENU-PROFILES.md', 'DEVELOPMENT.md', 'VERIFICATION.md',
         'examples/entity-models/graveyard.json', 'integration/README.md',
         'tools/stage.py', 'tools/geyser_runtime.py', 'tools/geyser-item-tags.json', 'tools/dependencies.json', 'tools/avaritia_ae2_recipe.py',
         'tools/audit_packs.py', 'tools/vanilla-terrain.json', 'tools/sound_index.py', 'tools/compare_block_shapes.py',
         'tools/test_compare_block_shapes.py']


def provenance():
    if (ROOT / '.git').exists():
        head = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
        return head, bool(subprocess.check_output(['git', 'status', '--porcelain'], cwd=ROOT))
    # The recovery bundle includes a complete snapshot beside the Git data.
    head = (ROOT.parent / 'git' / 'HEAD.txt').read_text(encoding='utf-8').splitlines()[0].split()
    if len(head) != 2 or head[0] != 'commit' or len(head[1]) != 40:
        raise ValueError('Could not establish upstream revision')
    return head[1], True


def kit(target):
    target = target.absolute()
    if target.exists() or target.is_symlink() or target.suffix != '.zip':
        raise ValueError('Choose a new ZIP filename')
    version = next(row.split('=', 1)[1] for row in (ROOT / 'gradle.properties').read_text().splitlines()
                   if row.startswith('version='))
    files = {name: (ROOT / name).read_bytes() for name in FILES}
    files['tools/texture-aliases.json'] = (ROOT / 'shared/src/main/resources/hydraulic/texture-aliases.json').read_bytes()
    for loader, metadata in [('fabric', 'fabric.mod.json'), ('neoforge', 'META-INF/neoforge.mods.toml')]:
        filename = f'hydraulic-{loader}.jar'
        artifact = ROOT / loader / 'build/libs' / filename
        with ZipFile(artifact) as jar:
            if jar.testzip() or version not in jar.read(metadata).decode('utf-8'):
                raise ValueError('Invalid or stale build ' + filename)
            if any(name.startswith('qa/') or name.endswith('hydraulic-qa.mixins.json') for name in jar.namelist()):
                raise ValueError('Unexpected fixture classes in ' + filename)
            for cls in ['pack/StartupSizes', 'menu/ComputerForms', 'block/BlockPermutations', 'protocol/GeyserCodecs']:
                if 'org/geysermc/hydraulic/' + cls + '.class' not in jar.namelist():
                    raise ValueError(f'Missing {cls} in {filename}')
        files['mods/' + filename] = artifact.read_bytes()
    commit, modified = provenance()
    info = {'version': version, 'minecraft': '26.3', 'java': 25, 'geyser_build': 1333,
            'upstream': 'https://github.com/GeyserMC/Hydraulic',
            'base_commit': commit, 'modified': modified}
    files['BUILD.json'] = (json.dumps(info, indent=2) + '\n').encode('utf-8')
    files['SHA256SUMS'] = ''.join(f'{sha256(data).hexdigest()}  {name}\n'
                                  for name, data in sorted(files.items())).encode('ascii')
    target.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=target.parent) as tmp:
        path = Path(tmp) / target.name
        with ZipFile(path, 'w') as package:
            for name, data in sorted(files.items()):
                member = ZipInfo(KIT + '/' + name, date_time=(2000, 1, 1, 0, 0, 0))
                member.external_attr = 0o100644 << 16
                package.writestr(member, data, compress_type=ZIP_DEFLATED, compresslevel=9)
        with ZipFile(path) as package:
            for name, data in files.items():
                if package.read(KIT + '/' + name) != data:
                    raise ValueError('Archive differs from ' + name)
        target.hardlink_to(path)
    print(sha256(target.read_bytes()).hexdigest(), ' ' + target.name)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path, help='New development ZIP file')
    kit(parser.parse_args().output)
