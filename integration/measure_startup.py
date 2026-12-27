#!/usr/bin/env python3
"""Measure one cold conversion and one isolated replay on a pinned Fabric or NeoForge fixture.

Use a pristine, empty QA world and a template with NO world, caches or players.
Each launch gets a new private copy. Reports and JFRs stay in the private output.
"""
import argparse
from dataclasses import dataclass
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
from tempfile import TemporaryDirectory
import threading
import time

FLAGS = [
    "-Xmx5400m", "-XX:TieredStopAtLevel=4", "-XX:CICompilerCount=2",
    "-Dhydraulic.integration=true", "-Dhydraulic.integration.timings=true",
    "-Dhydraulic.integration.matrix=false", "-Dhydraulic.integration.interactive=true",
    "-Dhydraulic.integration.transfers=true", "-Dhydraulic.integration.transport=true",
    "-Dhydraulic.integration.batches=true", "-Dhydraulic.integration.families=true",
    "-Dhydraulic.integration.modelBlock=computercraft:cable",
    "-Dhydraulic.integration.componentDetails=waystones:purpur_waystone",
]


@dataclass(frozen=True)
class Fixture:
    config: str
    mods: int
    packs: int
    chunks: int
    action: str
    command: tuple[str, ...]
    extra_flags: tuple[str, ...] = ()


FIXTURES = {
    "fabric": Fixture("Geyser-Fabric", 34, 28, 140,
                      "Cooking pot · live timer, display-only meal, stale result and cooked rice from one rice and one bowl",
                      ("-jar", "fabric-server-launch.jar", "nogui")),
    "neoforge": Fixture("Geyser-NeoForge", 29, 30, 101,
                        "Filing cabinet · rejected stackable material, stored, reopened, searched and retrieved one tool",
                        ("@libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt", "nogui"),
                        ("-Dhydraulic.integration.nativeFurniture=true",)),
}

MARKS = {
    "java_ms": 'For help, type "help"',
    "geyser_start_ms": "Loading Geyser version",
    "geyser_ms": "Run /geyser help",
    "tick_end_ms": "[HYDRAULIC-TICK]",
    "client_ms": "Registry scope ·",
    "transfer_ms": "Pack transfer · 2259 ·",
    "decoded_ms": "StartGame and ItemComponent ·",
    "usable_ms": FIXTURES["fabric"].action,
    "pass_ms": "[HYDRAULIC-TEST] PASS ·",
}
LEDGER = "hydraulic-qa-packs-2259.txt"
STORE = Path("config/hydraulic/storage")
CACHE = Path("config/hydraulic/cache")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def digest(path):
    h = sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def tree(root, skip=()):
    h = sha256()
    for p in sorted(root.rglob('*')):
        require(not p.is_symlink(), "Use only regular files in a clean QA fixture")
        key = p.relative_to(root).as_posix()
        if p.is_file() and key not in skip:
            h.update(key.encode() + b'\x00' + bytes.fromhex(digest(p)))
    return h.hexdigest()


def guard(base, fixture=FIXTURES["fabric"]):
    require((base / '.hydraulic-qa-world').is_file(), "Missing disposable QA marker")
    for path in ('world', STORE, CACHE, 'usercache.json', LEDGER):
        require(not (base / path).exists(), f"Unexpected {path} in template")
    props = (base / 'server.properties').read_text().splitlines()
    for item in ('server-ip=127.0.0.1', 'server-port=25565', 'online-mode=true', 'max-tick-time=60000',
                 'white-list=true', 'enforce-secure-profile=true', 'enable-rcon=false', 'enable-query=false',
                 'level-name=world', 'level-seed=837', 'generate-structures=false',
                 'simulation-distance=3', 'view-distance=3'):
        require([p for p in props if p.startswith(item.split('=')[0] + '=')] == [item], f"Expected {item}")
    require((base / 'config' / fixture.config / 'config.yml').read_text().splitlines() ==
            ['config-version: 12', 'bedrock:', '  address: 127.0.0.1', '  port: 19132'],
            "Use the loopback Geyser fixture with default authentication")


def supervise(root, dest, cpus, mode, fixture):
    milestones = {**MARKS, "usable_ms": fixture.action}
    target = dest / 'startup.jfr'
    cmd = ['taskset', '-c', cpus, 'java', *FLAGS, *fixture.extra_flags, '-Dhydraulic.integration.packCache=' + mode,
           f'-XX:StartFlightRecording=filename={target},settings=profile,disk=true,dumponexit=true,maxsize=180M',
           *fixture.command]
    marks = {}
    failed = []
    with (dest / 'server.log').open('x') as raw, (dest / 'events.txt').open('x') as events:
        origin = time.monotonic_ns()
        proc = subprocess.Popen(cmd, cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, text=True, encoding='utf8', errors='replace')

        def stop():
            try:
                proc.stdin.write('stop\n')
                proc.stdin.flush()
            except (BrokenPipeError, ValueError):
                pass

        def timeout():
            failed.append("QA time budget exceeded")
            stop()
            try:
                proc.wait(timeout=45)
            except subprocess.TimeoutExpired:
                proc.terminate()

        watch = threading.Timer(490, timeout)
        watch.daemon = True
        watch.start()
        try:
            for line in proc.stdout:
                elapsed = (time.monotonic_ns() - origin) // 1_000_000
                # taskset sets its mask just before exec. Wait for JVM output.
                if 'affinity' not in marks and proc.poll() is None:
                    marks['affinity'] = sorted(os.sched_getaffinity(proc.pid))
                raw.write(line)
                raw.flush()
                for key, match in milestones.items():
                    if match in line and key not in marks:
                        marks[key] = elapsed
                        print(elapsed, key, file=events, flush=True)
                if '[HYDRAULIC-TIMING]' in line or '[HYDRAULIC-TICK]' in line:
                    marks.update((k, int(v)) for k, v in re.findall(r'(\w+)=(\d+)', line))
                if "Can't keep up!" in line and "lag_ms" not in marks:
                    match = re.search(r'Running (\d+)ms', line)
                    if match:
                        marks["lag_ms"] = int(match[1])
                if '[HYDRAULIC-TEST] Pack transfer · 2259' in line:
                    match = re.search(rf'{fixture.packs} Hydraulic · {fixture.packs + 1} total · '
                                      r'(\d+) chunks · (\d+) bytes · SHA-256 and stack verified', line)
                    if match:
                        marks['chunks'], marks['bytes'] = map(int, match.groups())
                if 'A single server tick took' in line:
                    failed.append("watchdog")
                if '[HYDRAULIC-TEST] FAIL' in line:
                    failed.append("failed assertion")
                    stop()
                if '[HYDRAULIC-TEST] PASS ·' in line:
                    marks['assertions'] = int(re.search(r'PASS · (\d+)', line)[1])
                    stop()
        finally:
            watch.cancel()
            if proc.poll() is None:
                stop()
            try:
                proc.wait(timeout=60)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
                failed.append('abnormal shutdown')
            marks['exit'] = proc.returncode
            (dest / 'observed.json').write_text(json.dumps(marks) + '\n')
    require(not failed and not marks['exit'], str(failed) or 'Nonzero exit')
    require(target.stat().st_size > 0, "Missing JFR")
    require(all(k in marks for k in MARKS), "Missing readiness milestone")
    require(list(marks[k] for k in MARKS) == sorted(marks[k] for k in MARKS), "Milestones out of order")
    expected = [0] if cpus == '0' else [0, 1, 2, 3]
    require(marks['processors'] == len(expected) and marks['affinity'] == expected, 'CPU mismatch')
    require(marks['registered'] == fixture.packs and marks['attempted'] == (fixture.packs if mode == 'record' else 0), 'Incomplete registration')
    require((marks.get('chunks') == fixture.chunks and marks.get('bytes', 0) > 0) if mode == 'record'
            else marks.get('chunks') == marks.get('bytes') == 0, "Unexpected transfer")
    for mark in ('geyser', 'usable', 'tick_end'):
        marks['java_to_' + mark + '_ms'] = marks[mark + '_ms'] - marks['java_ms']
    return marks


def run(a):
    fixture = FIXTURES[a.loader]
    guard(a.base, fixture)
    for d in ('playerdata', 'players', 'stats', 'advancements'):
        require(not any(p.is_file() for p in (a.world / d).rglob('*')), "World must have no players")
    require((a.world / 'level.dat').is_file() and not (a.world / 'session.lock').exists(), 'Expected a pristine QA world')
    require((a.vanilla / 'vanilla-assets.zip.version').read_text().strip() == '26.3', 'Vanilla asset version')
    require(not a.output.exists(), 'Do not overwrite a previous result')
    a.output.mkdir(parents=True, mode=0o700)
    skip = ('mods/hydraulic.jar', 'mods/hydraulic-qa.jar')
    inputs = dict(base=tree(a.base, skip), world=tree(a.world), vanilla=tree(a.vanilla), jar=digest(a.jar),
                  qa=digest(a.qa), cpus=a.cpus, flags=[*FLAGS, *fixture.extra_flags], java=digest(Path(shutil.which('java'))))
    # Preserve the original Fabric input schema so older records can still be replayed.
    if a.loader != "fabric":
        inputs["loader"] = a.loader
    (a.output / 'inputs.json').write_text(json.dumps(inputs) + '\n')
    cold = a.output / 'record'
    modes = ('record', 'replay')
    if a.replay_from:
        # Independent warm control when a cold start on the target CPU failed.
        # Check every non-affinity input, including the production JAR and world.
        cold = a.replay_from / 'record'
        original = json.loads((a.replay_from / 'inputs.json').read_text())
        original['cpus'] = a.cpus
        require(original == inputs, 'Unmatched origin for warm control')
        verified = json.loads((cold / 'verified.json').read_text())
        require(verified['attempted'] == verified['registered'] == fixture.packs, 'Expected a complete cold record')
        cold_hash = verified['packs']
        modes = ('replay',)
    for mode in modes:
        dest = a.output / mode
        dest.mkdir()
        with TemporaryDirectory(dir=dest) as temp:
            root = Path(temp) / 'server'
            shutil.copytree(a.base, root)
            for name, path in zip(skip, (a.jar, a.qa)):
                shutil.copy2(path, root / name)
            guard(root, fixture)
            require(len(list((root / 'mods').glob('*.jar'))) == fixture.mods and tree(root, skip) == inputs['base'], 'Template drift')
            require(all(digest(root / name) == inputs[key] for name, key in zip(skip, ('jar', 'qa'))), 'JAR mismatch')
            shutil.copytree(a.world, root / 'world')
            shutil.copytree(a.vanilla, root / CACHE)
            require(tree(root / 'world') == inputs['world'] and tree(root / CACHE) == inputs['vanilla'], "Input drift")
            if mode == 'replay':
                shutil.copytree(cold / 'storage', root / STORE)
                shutil.copy2(cold / LEDGER, root / LEDGER)
                require(tree(root / STORE) == cold_hash, "Replay source differs")
            print(a.output.name, mode, 'launch', flush=True)
            marks = supervise(root, dest, a.cpus, mode, fixture)
            require(tree(root / CACHE) == inputs['vanilla'], 'Vanilla cache changed')
            require(len(list((root / STORE).glob('*/*.mcpack'))) == fixture.packs, 'Wrong archive count')
            if mode == 'record':
                cold_hash = tree(root / STORE)
                shutil.copytree(root / STORE, dest / 'storage')
                shutil.copy2(root / LEDGER, dest / LEDGER)
            require(tree(root / STORE) == cold_hash and digest(root / LEDGER) == digest(cold / LEDGER), 'Replay changed')
            marks['packs'] = cold_hash
            (dest / 'verified.json').write_text(json.dumps(marks) + '\n')
            print(a.output.name, mode, 'verified', {k: marks[k] for k in
                  ('java_ms', 'geyser_ms', 'first_tick_us', 'usable_ms', 'registry_ms', 'wait_ms', 'assertions')}, flush=True)


if __name__ == '__main__':
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    for option in ('base', 'world', 'vanilla', 'qa', 'jar', 'output'):
        parser.add_argument('--' + option, type=Path, required=True)
    parser.add_argument('--loader', choices=FIXTURES, default='fabric', help='Pinned 28-pack Fabric or 30-pack NeoForge lab')
    parser.add_argument('--cpus', choices=['0', '0-3'], required=True)
    parser.add_argument('--replay-from', type=Path, help='Reuse this exact build’s verified record for a warm-only control')
    args = parser.parse_args()
    args.output = args.output.resolve()
    run(args)
