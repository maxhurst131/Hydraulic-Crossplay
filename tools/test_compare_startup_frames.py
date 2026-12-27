import unittest

import compare_startup_frames as audit


def example(start=200, item=20):
    lines = []
    for protocol in audit.PROTOCOLS:
        lines.append(f"StartGame wire · protocol {protocol} · {start} bytes before compression")
        sizes = []
        for n, (name, packet_id) in enumerate(audit.PACKETS, 1):
            payload = start if n == 1 else item if n == 2 else 10
            header = 2 if packet_id >= 128 else 1
            prefix = 2 if payload + header >= 128 else 1
            size = payload + header + prefix
            sizes.append(size)
            lines.append(f"Startup frame · {protocol} · {n} · {name} · id {packet_id} · "
                         f"payload {payload} · header {header} · prefix {prefix} · framed {size}")
        for mtu in (576, 1200, 1400, 1492):
            lines.append(f"RakNet startup · {protocol} · MTU {mtu} · 2 batches · largest {sizes[0]} · "
                         f"{sum(sizes)} bytes · 90 compressed")
        lines.append(f"Startup batch · {protocol} · {sum(sizes)} bytes · 86 compressed")
    lines.append("PASS · 123 assertions")
    return "\n".join(audit.MARKER + line for line in lines)


class StartupFrameAuditTest(unittest.TestCase):
    def test_all_five_protocols_and_replay(self):
        a, b = audit.parse(example()), audit.parse(example(180))
        rows = audit.compare(a, b)
        self.assertEqual([r[0] for r in rows], [2168, 2169, 2193, 2225, 2259])
        self.assertEqual((2259, 276, 256, 20, 10485504), rows[-1])
        self.assertEqual(0, audit.compare(b, b, same=True)[0][3])
        self.assertEqual([1, 1, 2, 2, 3, 4], [audit.width(i) for i in (0, 127, 128, 16383, 16384, 1 << 21)])

    def test_rejects_wrong_framing_and_disagreement(self):
        for before, after in [("id 11", "id 12"), ("header 2", "header 1"), ("prefix 2", "prefix 1"),
                              ("framed 203", "framed 204"), ("200 bytes before", "199 bytes before"),
                              ("276 bytes", "277 bytes"), ("276 bytes · 86", "275 bytes · 86"),
                              ("MTU 1200", "MTU 576"), ("largest 203", "largest 200")]:
            with self.subTest(before=before), self.assertRaises(ValueError):
                audit.parse(example().replace(before, after, 1))

    def test_partial_failed_or_multiple_boot_logs_are_rejected(self):
        log = example()
        for invalid in (log.split("PASS")[0], log + "\n" + log, log.replace("PASS", "FAIL"),
                        log.replace("2259", "2225"), log + "\nA single server tick took 60 seconds"):
            with self.subTest(last=invalid[-36:]), self.assertRaises(ValueError):
                audit.parse(invalid)

    def test_forbids_growth_other_frames_or_a_changed_replay(self):
        ref = audit.parse(example())
        for start, item, replay in [(210, 20, False), (180, 21, False), (180, 20, True)]:
            with self.subTest(start=start, item=item), self.assertRaises(ValueError):
                audit.compare(ref, audit.parse(example(start, item)), same=replay)


if __name__ == "__main__":
    unittest.main()
