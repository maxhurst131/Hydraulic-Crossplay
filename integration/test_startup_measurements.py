"""Small offline tests for the paired startup report. No game, accounts or network."""
from contextlib import redirect_stderr
from io import StringIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from compare_startups import compare
from measure_startup import FIXTURES, guard


def store(path, values):
    path.write_text(json.dumps(values))


class ComparisonTests(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.left = Path(tmp.name) / 'old'
        self.right = Path(tmp.name) / 'new'
        self.modes = ('record', 'replay')
        self.inputs = dict(base='fixture', world='pristine', vanilla='assets', qa='test', cpus='0',
                           flags=['-Xmx5400m'], java='jdk')
        for path in (self.left, self.right):
            path.mkdir()
            store(path / 'inputs.json', dict(self.inputs, jar=path.name))
            for mode in self.modes:
                (path / mode).mkdir()
                row = dict(java_ms=100, geyser_ms=150, tick_end_ms=152, first_tick_us=1200,
                           client_ms=180, transfer_ms=190, decoded_ms=200, usable_ms=211,
                           pass_ms=222, exit=0, processors=1, affinity=[0], assertions=321,
                           registered=28, attempted=28, chunks=140, bytes=1024, java_to_geyser_ms=50)
                if mode == 'replay':
                    row.update(attempted=0, chunks=0, bytes=0)
                store(path / mode / 'verified.json', row)

    def rows(self):
        with redirect_stderr(StringIO()):
            return list(compare([(self.left, self.right)], self.modes))

    def test_includes_both_modes_only_in_pairs(self):
        self.assertEqual([r[:3] for r in self.rows()], [[1, m, a] for m in self.modes for a in ('before', 'after')])

    def test_failed_or_incomplete_peer_is_never_counted(self):
        path = self.right / 'record/verified.json'
        row = json.loads(path.read_text())
        for key, value in (('exit', 1), ('affinity', [4]), ('processors', 4), ('assertions', 320),
                           ('attempted', 0), ('usable_ms', 120), ('chunks', 0), ('java_to_geyser_ms', 60)):
            with self.subTest(key=key):
                store(path, {**row, key: value})
                self.assertEqual([r[1] for r in self.rows()], ['replay', 'replay'])
        path.rename(path.with_name('observed.json'))
        self.assertEqual([r[1] for r in self.rows()], ['replay', 'replay'])

    def test_inputs_must_match_except_distinct_production_builds(self):
        for key in [*self.inputs, 'jar']:
            with self.subTest(key=key):
                store(self.right / 'inputs.json', {**self.inputs, 'jar': self.right.name, key: self.left.name})
                self.assertEqual(self.rows(), [])

    def test_neoforge_keeps_its_own_pack_and_transfer_totals(self):
        for path in (self.left, self.right):
            store(path / 'inputs.json', {**self.inputs, 'loader': 'neoforge', 'jar': path.name})
        self.assertEqual(self.rows(), [])  # Existing 28-pack Fabric numbers are not a NeoForge pass.
        for path in (self.left, self.right):
            for mode in self.modes:
                record = path / mode / 'verified.json'
                row = json.loads(record.read_text())
                store(record, {**row, 'registered': 30, 'attempted': 30 if mode == 'record' else 0,
                               'chunks': 101 if mode == 'record' else 0})
        self.assertEqual(len(self.rows()), 4)
        wrong = self.right / 'record/verified.json'
        store(wrong, {**json.loads(wrong.read_text()), 'chunks': 140})
        self.assertEqual([r[1] for r in self.rows()], ['replay', 'replay'])
        store(self.left / 'inputs.json', {**self.inputs, 'jar': self.left.name})
        self.assertEqual(self.rows(), [])

    def test_neoforge_requires_its_own_loopback_config_and_unchanged_protections(self):
        base = self.left
        (base / '.hydraulic-qa-world').touch()
        props = base / 'server.properties'
        protected = ('server-ip=127.0.0.1', 'server-port=25565', 'online-mode=true', 'max-tick-time=60000',
                     'white-list=true', 'enforce-secure-profile=true', 'enable-rcon=false', 'enable-query=false',
                     'level-name=world', 'level-seed=837', 'generate-structures=false',
                     'simulation-distance=3', 'view-distance=3')
        config = base / 'config/Geyser-NeoForge/config.yml'
        config.parent.mkdir(parents=True)
        config.write_text('config-version: 12\nbedrock:\n  address: 127.0.0.1\n  port: 19132\n')
        original = '\n'.join(protected) + '\n'
        props.write_text(original)
        guard(base, FIXTURES['neoforge'])
        with self.assertRaises(FileNotFoundError):
            guard(base)
        for key in protected[:8]:
            props.write_text(original.replace(key, ''))
            with self.subTest(key=key), self.assertRaises(ValueError):
                guard(base, FIXTURES['neoforge'])
        props.write_text(original)
        config.write_text(config.read_text().replace('127.0.0.1', '0.0.0.0'))
        with self.assertRaises(ValueError):
            guard(base, FIXTURES['neoforge'])

    def test_no_double_counting(self):
        with self.assertRaises(ValueError):
            list(compare([(self.left, self.right)] * 2, self.modes))


if __name__ == '__main__':
    unittest.main()
