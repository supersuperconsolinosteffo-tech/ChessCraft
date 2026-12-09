#!/usr/bin/env python3
"""
Deterministic, alignment-aware APK repacker.

Merges the aapt2-linked base APK with d8's classes.dex into the final unsigned APK.

Android has hard layout requirements that a naive `zip` repack violates:
  * resources.arsc MUST be stored uncompressed and its data offset MUST be
    4-byte aligned (enforced since Android 11 / API 30);
  * any uncompressed entry should keep its data offset 4-byte aligned;
  * uncompressed .so libraries must be page aligned (no .so here, handled anyway).

Usage: pack_apk.py <base.apk> <classes.dex> <output.apk>
"""
import struct
import sys
import zlib
import zipfile

ALIGN_GENERAL = 4
ALIGN_NATIVE = 4096


def read_local_entries(path):
    """Read local file headers in order with raw (compressed) bytes."""
    entries = []
    with open(path, "rb") as fh:
        data = fh.read()
    pos = 0
    size = len(data)
    while pos + 4 <= size:
        sig = data[pos:pos + 4]
        if sig == b"PK\x03\x04":
            (sig, ver, flag, method, mtime, mdate, crc, csize, usize,
             nlen, elen) = struct.unpack_from("<IHHHHHIIIHH", data, pos)
            if flag & 0x08:
                raise SystemExit(f"{path}: entry uses streaming data descriptor (flag bit 3); unsupported")
            name = data[pos + 30:pos + 30 + nlen].decode("utf-8")
            extra_off = pos + 30 + nlen
            data_off = extra_off + elen
            raw = data[data_off:data_off + csize]
            entries.append({
                "name": name,
                "method": method,
                "flag": flag,
                "crc": crc,
                "csize": csize,
                "usize": usize,
                "raw": raw,
                "unix_mode": 0o100644,
            })
            pos = data_off + csize
        elif sig == b"PK\x01\x02" or sig == b"PK\x05\x06" or sig == b"PK\x06\x06":
            break
        else:
            raise SystemExit(f"{path}: unknown signature {sig!r} at offset {pos}")
    return entries


def alignment_for(name):
    if name.endswith(".so"):
        return ALIGN_NATIVE
    # uncompressed non-dex entries (resources.arsc, stored png/wav/…) all get 4 bytes
    return ALIGN_GENERAL


def main():
    base_apk, classes_dex, out_path = sys.argv[1], sys.argv[2], sys.argv[3]

    entries = read_local_entries(base_apk)
    names = [e["name"] for e in entries]
    if "resources.arsc" not in names:
        raise SystemExit("base APK is missing resources.arsc")
    if "AndroidManifest.xml" not in names:
        raise SystemExit("base APK is missing AndroidManifest.xml")

    with open(classes_dex, "rb") as fh:
        dex_bytes = fh.read()
    # always replace any stale classes.dex, then append ours in canonical position
    entries = [e for e in entries if e["name"] != "classes.dex"]
    entries.append({
        "name": "classes.dex",
        "method": zipfile.ZIP_DEFLATED,
        "flag": 0x800,  # UTF-8 names
        "crc": zlib.crc32(dex_bytes) & 0xFFFFFFFF,
        "csize": None,
        "usize": len(dex_bytes),
        "raw": None,
        "payload": dex_bytes,
        "unix_mode": 0o100644,
    })

    dos_time = (1980 - 1980) << 9 | (1 << 5) | 1
    dos_date = (1980 - 1980) << 9 | (1 << 5) | 1

    out = bytearray()
    central = []

    def put_entry(entry):
        nonlocal out
        name_bytes = entry["name"].encode("utf-8")
        method = entry["method"]
        payload = entry.get("payload")
        if payload is None:
            payload = entry["raw"]
            raw = payload
        else:
            if method == zipfile.ZIP_DEFLATED:
                co = zlib.compressobj(9, zlib.DEFLATED, -15)
                raw = co.compress(payload) + co.flush()
            else:
                raw = payload
        crc = entry["crc"]
        usize = entry["usize"]
        csize = len(raw)

        # decide local extra padding for stored entries that must be aligned
        extra_local = b""
        if method == zipfile.ZIP_STORED:
            align = alignment_for(entry["name"])
            base = len(out)
            pre = base + 30 + len(name_bytes)
            pad = (align - (pre % align)) % align
            if pad:
                # zipalign-style padding via an extra field of exactly (pad mod align) bytes.
                # An extra field needs >= 4 bytes of header, so round up to pad + 4
                # (still congruent with pad modulo the 4-byte alignment).
                extra_len = pad
                while extra_len < 4:
                    extra_len += 4
                extra_local = struct.pack("<HH", 0xD935, extra_len - 4) + b"\0" * (extra_len - 4)

        local_offset = len(out)
        header = struct.pack(
            "<IHHHHHIIIHH",
            0x04034B50,
            20,  # version needed: 2.0
            entry["flag"],
            method,
            dos_time,
            dos_date,
            crc,
            csize,
            usize,
            len(name_bytes),
            len(extra_local),
        )
        out += header + name_bytes + extra_local + raw

        central.append((entry, name_bytes, method, dos_time, dos_date, crc, csize, usize, local_offset))

    for entry in entries:
        put_entry(entry)

    central_offset = len(out)
    central_size = 0
    for entry, name_bytes, method, dos_time, dos_date, crc, csize, usize, local_offset in central:
        header = struct.pack(
            "<IHHHHHHIIIHHHHHII",
            0x02014B50,
            (3 << 8) | 20,  # version made by: unix / 2.0
            20,              # version needed
            entry["flag"],
            method,
            dos_time,
            dos_date,
            crc,
            csize,
            usize,
            len(name_bytes),
            0,  # extra len
            0,  # comment len
            0,  # disk number
            0,  # internal attrs
            entry["unix_mode"] << 16,  # external attrs: unix regular file, 0644
            local_offset,
        )
        out += header + name_bytes
        central_size += len(header) + len(name_bytes)

    end = struct.pack(
        "<IHHHHIIH",
        0x06054B50,
        0, 0,
        len(central),
        len(central),
        central_size,
        central_offset,
        0,
    )
    out += end

    with open(out_path, "wb") as fh:
        fh.write(out)

    # summary for the build log
    for entry, name_bytes, method, dos_time, dos_date, crc, csize, usize, local_offset in central:
        if entry["name"] == "resources.arsc":
            data_off = local_offset + 30 + len(name_bytes)
            print(f"resources.arsc: method={method} csize={csize} data_offset={data_off} aligned4={data_off % 4 == 0}")


if __name__ == "__main__":
    main()
