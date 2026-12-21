import unittest

from compare_block_shapes import compare


class ShapeChecks(unittest.TestCase):
    def test_only_changed_name_matches(self):
        a = {"state": "model.a\t" + "a" * 64}
        b = {"state": "model.b\t" + "a" * 64}
        self.assertEqual(1, compare(a, b, {"model.a": "content"}, {"model.b": "content"})["aliased"])
        self.assertEqual(1, compare(a, b, {"model.a": "one"}, {"model.b": "two"})["changed"])
        self.assertEqual(1, compare(a, a, {}, {})["changed"])
        self.assertEqual(1, compare(a, {}, {}, {})["missing"])
        self.assertEqual(1, compare({}, b, {}, {})["extra"])

    def test_overlay_and_remaining_components_checked(self):
        a = {"active:waystone": "minecraft:geometry.full_block\t" + "a" * 64}
        b = {"active:waystone": "minecraft:geometry.full_block\t" + "b" * 64}
        self.assertEqual(1, compare(a, b, {}, {})["changed"])
        result = compare(a, a, {}, {})
        self.assertEqual((0, 1, 0), (result["states"], result["overlays"], result["changed"]))


if __name__ == "__main__":
    unittest.main()
