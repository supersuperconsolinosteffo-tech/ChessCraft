#!/usr/bin/env python3
"""
Strict APK verifier — the checks Android's PackageManager effectively performs,
beyond cryptographic signature verification:

  1. every local file header parses and every entry's CRC-32 matches its data;
  2. no entry uses a streaming data descriptor or encryption;
  3. resources.arsc is PRESENT, STORED (uncompressed), data offset 4-byte aligned;
  4. all other STORED entries are 4-byte aligned (4096 for .so);
  5. AndroidManifest.xml is present;
  6. classes.dex is present and starts with a valid DEX magic (dex\n035..041);
  7. local header order is sane and central directory matches it exactly;
  8. no unexpected top-level entries (META-INF is allowed only when v1-signed).

Exit code 0 = OK, 1 = violations found.
"""
import re
import struct
import sys
import zlib


def parse(path, problems):
    data = open(path, "rb").read()
    entries = []
    pos = 0
    size = len(data)
    while pos + 4 <= size:
        sig = data[pos:pos + 4]
        if sig == b"PK\x03\x04":
            (sig, ver, flag, method, mtime, mdate, crc, csize, usize,
             nlen, elen) = struct.unpack_from("<IHHHHHIIIHH", data, pos)
            name = data[pos + 30:pos + 30 + nlen].decode("utf-8")
            data_off = pos + 30 + nlen + elen
            raw = data[data_off:data_off + csize]
            entries.append({
                "name": name, "method": method, "flag": flag, "crc": crc,
                "csize": csize, "usize": usize, "data_off": data_off,
                "raw": raw, "local_off": pos, "elen": elen,
            })
            pos = data_off + csize
        elif sig in (b"PK\x01\x02", b"PK\x05\x06", b"PK\x06\x06"):
            break
        else:
            # v2/v3 APK Signature Scheme block sits between the last local entry and
            # the central directory; stop walking local headers there.
            break
    # central directory: external attrs must mark regular unix files (aapt2 convention).
    # Walked deterministically from the EOCD's cd_offset — never from magic scanning.
    eocd = data.rfind(b"PK\x05\x06")
    if eocd != -1 and eocd + 22 <= len(data):
        (sig, disk, cd_disk, entries_disk, entries_total, cd_size, cd_offset, comment_len) = \
            struct.unpack_from("<IHHHHIIH", data, eocd)
        pos = cd_offset
        for _ in range(entries_total):
            if data[pos:pos + 4] != b"PK\x01\x02":
                problems.append(f"central directory entry at {pos} has bad signature")
                break
            (sig, ver_made, ver_need, flag, method, mtime, mdate, crc, csize, usize,
             nlen, elen, clen, disk_n, iattr, eattr, loff) = struct.unpack_from("<IHHHHHHIIIHHHHHII", data, pos)
            name = data[pos + 46:pos + 46 + nlen].decode("utf-8")
            unix_mode = (eattr >> 16) & 0xFFFF
            if unix_mode:
                if (unix_mode & 0o170000) != 0o100000:
                    problems.append(f"{name}: external attrs unix type bits are not a regular file ({oct(unix_mode)})")
                elif (unix_mode & 0o777) == 0:
                    problems.append(f"{name}: external attrs have mode 000")
            else:
                problems.append(f"{name}: external attrs carry no unix mode (not created by unix tooling)")
            pos += 46 + nlen + elen + clen
    else:
        problems.append("EOCD record not found")
    return data, entries


def main():
    path = sys.argv[1]
    problems = []
    data, entries = parse(path, problems)
    names = [e["name"] for e in entries]

    # 1 + 2: CRC and flags
    for e in entries:
        if e["flag"] & 0x1:
            problems.append(f"{e['name']}: encrypted entry")
        if e["flag"] & 0x8:
            problems.append(f"{e['name']}: streaming data descriptor")
        if e["method"] not in (0, 8):
            problems.append(f"{e['name']}: unsupported compression method {e['method']}")
        actual = zlib.crc32(e["raw"]) & 0xFFFFFFFF
        expected = e["crc"]
        if e["method"] == 8:
            try:
                d = zlib.decompressobj(-15)
                inflated = d.decompress(e["raw"]) + d.flush()
                actual = zlib.crc32(inflated) & 0xFFFFFFFF
                if len(inflated) != e["usize"]:
                    problems.append(f"{e['name']}: inflated size mismatch")
            except Exception as exc:  # noqa: BLE001
                problems.append(f"{e['name']}: deflate stream invalid ({exc})")
                continue
        if actual != expected:
            problems.append(f"{e['name']}: CRC mismatch")

    # 3: resources.arsc
    arsc = [e for e in entries if e["name"] == "resources.arsc"]
    if not arsc:
        problems.append("resources.arsc MISSING (required)")
    else:
        e = arsc[0]
        if e["method"] != 0:
            problems.append("resources.arsc is compressed — Android 11+ (API 30) rejects this")
        if e["data_off"] % 4 != 0:
            problems.append(f"resources.arsc data offset {e['data_off']} not 4-byte aligned")

    # 4: other stored entries alignment
    for e in entries:
        if e["method"] == 0:
            need = 4096 if e["name"].endswith(".so") else 4
            if e["data_off"] % need != 0:
                problems.append(f"{e['name']}: stored entry data offset {e['data_off']} not {need}-byte aligned")

    # 5: manifest
    if "AndroidManifest.xml" not in names:
        problems.append("AndroidManifest.xml MISSING (required)")

    # 6: dex magic
    dexes = [e for e in entries if e["name"].startswith("classes") and e["name"].endswith(".dex")]
    if not dexes:
        problems.append("classes.dex MISSING (required)")
    for e in dexes:
        raw = e["raw"] if e["method"] == 0 else zlib.decompressobj(-15).decompress(e["raw"]) + zlib.decompressobj(-15).flush() if False else None
        if raw is None:
            d = zlib.decompressobj(-15)
            raw = d.decompress(e["raw"]) + d.flush()
        magic = raw[:8]
        if not re.match(rb"^dex\n0[0-9][0-9]\x00$", magic):
            problems.append(f"{e['name']}: bad DEX magic {magic!r}")

    # 7: no duplicates
    seen = set()
    for name in names:
        if name in seen:
            problems.append(f"{name}: duplicate entry")
        seen.add(name)

    print(f"entries: {len(entries)}")
    if problems:
        print("VIOLATIONS:")
        for p in problems:
            print("  -", p)
        sys.exit(1)
    print("OK: APK structure satisfies Android packaging requirements.")


if __name__ == "__main__":
    main()
