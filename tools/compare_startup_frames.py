#!/usr/bin/env python3
"""Check the six uncompressed startup frames in two full registry lab logs.

Use the five-protocol matrix with frameSizes, batches and transport enabled.
Only the size of StartGame may differ. Use --same for a cached replay.
Check lab inputs, server exit, pack contents and decoded definitions separately.
"""
import argparse
from pathlib import Path
import re

PROTOCOLS = (2168, 2169, 2193, 2225, 2259)
PACKETS = (("StartGamePacket", 11), ("ItemComponentPacket", 162),
           ("BiomeDefinitionListPacket", 122), ("AvailableEntityIdentifiersPacket", 119),
           ("CameraPresetsPacket", 198), ("CreativeContentPacket", 145))
LIMIT = 10 * 1024 * 1024  # b1333, uncompressed bytes
MARKER = "[HYDRAULIC-TEST] "


def width(value):
    return max(1, (value.bit_length() + 6) // 7)


def parse(text):
    prefixes = ("StartGame wire", "Startup frame", "RakNet startup", "Startup batch", "PASS", "FAIL")
    rows = [line.partition(MARKER)[2].strip() for line in text.splitlines() if MARKER in line]
    events = iter(line for line in rows if line.startswith(prefixes))
    if "A single server tick took" in text:
        raise ValueError("Watchdog failure")

    def numbers(pattern):
        match = re.fullmatch(pattern, next(events, ""))
        if not match:
            raise ValueError(f"Missing, malformed or out of order · expected {pattern}")
        return tuple(map(int, match.groups()))

    result = {}
    for code in PROTOCOLS:
        wire, = numbers(rf"StartGame wire · protocol {code} · (\d+) bytes before compression")
        sizes = []
        for i, (name, packet_id) in enumerate(PACKETS, 1):
            payload, header, prefix, framed = numbers(
                rf"Startup frame · {code} · {i} · {name} · id {packet_id} · payload (\d+) · "
                r"header (\d+) · prefix (\d+) · framed (\d+)")
            if (not payload or header != width(packet_id) or prefix != width(payload + header)
                    or framed != payload + header + prefix or i == 1 and payload != wire):
                raise ValueError(f"Invalid {code} {name} framing")
            sizes.append(framed)
        total = sum(sizes)
        if total >= LIMIT:
            raise ValueError(f"No space below the b1333 decoder limit on {code}")
        for mtu in (576, 1200, 1400, 1492):
            count, largest, split, compressed = numbers(
                rf"RakNet startup · {code} · MTU {mtu} · (\d+) batches · largest (\d+) · "
                r"(\d+) bytes · (\d+) compressed")
            if (split != total or not compressed or not 1 <= count <= len(sizes)
                    or not max(sizes) <= largest <= total or largest * count < total):
                raise ValueError(f"Invalid {code} split at MTU {mtu}")
        batch, compressed = numbers(rf"Startup batch · {code} · (\d+) bytes · (\d+) compressed")
        if batch != total or not compressed:
            raise ValueError(f"Invalid {code} startup batch")
        result[code] = tuple(sizes)
    numbers(r"PASS · [1-9]\d* assertions")
    if next(events, None) is not None:
        raise ValueError("More than one result or unexpected extra frames")
    return result


def compare(before, after, same=False):
    summaries = []
    for code in PROTOCOLS:
        left, right = before[code], after[code]
        if left[1:] != right[1:]:
            raise ValueError(f"Frame sizes outside StartGame changed on {code}")
        savings = sum(left) - sum(right)
        if savings < 0 or same and savings:
            raise ValueError(f"Unexpected StartGame size change on {code}")
        summaries.append((code, sum(left), sum(right), savings, LIMIT - sum(right)))
    return summaries


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference", type=Path)
    parser.add_argument("candidate", type=Path)
    parser.add_argument("--same", action="store_true", help="require identical frame sizes")
    args = parser.parse_args()
    try:
        before, after = [parse(p.read_text(encoding="utf-8")) for p in (args.reference, args.candidate)]
        rows = compare(before, after, args.same)
    except (OSError, ValueError) as error:
        parser.exit(1, f"Startup frame comparison failed · {error}\n")
    print("protocol,before,after,saved,remaining")
    for row in rows:
        print(*row, sep=",")


if __name__ == "__main__":
    main()
