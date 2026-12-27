import unittest

import compare_permutations as audit


def block(rows, number=10):
    return {"vanilla_block_data": {"block_id": number},
            "properties": [{"name": "a", "enum": [0, 1, 2]}],
            "components": {"color": "base"},
            "permutations": [{"condition": test, "components": {"color": value}} for test, value in rows]}


class PermutationAuditTest(unittest.TestCase):
    def test_nested_or_is_part_of_one_original_clause(self):
        a = "((q.block_property('a')==1)||(q.block_property('a')==2))&&q.block_property('b')==0"
        b = "q.block_property('a')==0&&q.block_property('b')==1"
        before = {"mod:block": block([(a, "blue"), (b, "blue")])}
        after = {"mod:block": block([(f"({a})||({b})", "blue")])}
        self.assertEqual(1, audit.compare(before, after)["removed"])

    def test_changed_fields_holes_and_duplicate_guards_fail(self):
        before = {"mod:block": block([("a", "blue"), ("b", "blue")])}
        for candidate in [[("(a)||(b)", "red")], [("(a)||(a)", "blue")],
                          [("(a)||(b)||(c)", "blue")], [("a", "blue")],
                          [("(a)&&(b)", "blue")], [("a||b", "blue")]]:
            with self.subTest(candidate=candidate), self.assertRaises(ValueError):
                audit.compare(before, {"mod:block": block(candidate)})

    def test_base_declarations_and_collision_coordinates_must_match(self):
        x, y = {"origin": [1, 2, 3]}, {"origin": [0, 0, 0]}
        a, b = block([]), block([])
        for tag, boxes in ((a, [x, y]), (b, [y, x])):
            tag["components"]["minecraft:collision_box"] = {"boxes": boxes}
        self.assertEqual(0, audit.compare({"m:b": a}, {"m:b": b})["unions"])
        b["components"]["minecraft:collision_box"]["boxes"][0] = {"origin": [3, 2, 1]}
        with self.assertRaises(ValueError):
            audit.compare({"m:b": a}, {"m:b": b})
        for field in ["properties", "components"]:
            broken = dict(a)
            broken.pop(field)
            with self.assertRaises(ValueError):
                audit.compare({"m:b": a}, {"m:b": broken})

    def test_only_a_reordering_of_custom_ids_is_allowed(self):
        a = {"m:a": block([], 1), "m:b": block([], 2)}
        b = {"m:a": block([], 2), "m:b": block([], 1)}
        self.assertEqual(2, audit.compare(a, b)["definitions"])
        for invalid in (2, 3):
            with self.assertRaises(ValueError):
                audit.compare(a, {**b, "m:b": block([], invalid)})
        with self.assertRaises(ValueError):
            audit.compare({"minecraft:a": block([], 1), "m:b": block([], 2)},
                          {"minecraft:a": block([], 2), "m:b": block([], 1)})

    def test_union_length_uses_utf8_and_parentheses_must_balance(self):
        exact = "(" + "é" * 508 + ")||(ab)"
        self.assertEqual(1024, len(exact.encode()))
        self.assertEqual(["é" * 508, "ab"], audit.alternatives(exact))
        for test in (exact[:-1] + "c)", "(a)||()", "((a)||(b)", "(a)||(b))", "x(a)||(b)", "(a)||('b)"):
            with self.subTest(test=test), self.assertRaises(ValueError):
                audit.alternatives(test)


if __name__ == "__main__":
    unittest.main()
