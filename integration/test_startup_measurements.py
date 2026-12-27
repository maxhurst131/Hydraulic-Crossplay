"""Small offline tests for the paired startup report. No game, accounts or network."""
from contextlib import redirect_stderr
from io import StringIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from compare_startups import compare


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

    def test_no_double_counting(self):
        with self.assertRaises(ValueError):
            list(compare([(self.left, self.right)] * 2, self.modes))


if __name__ == '__main__':
    unittest.main()
