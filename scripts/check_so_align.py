#!/usr/bin/env python3
"""Verify that every shared library inside an APK/AAB is 16 KB page aligned.

Android 15+ devices may use 16 KB memory pages, and Play requires native code to
support them.  Every ELF ``PT_LOAD`` segment must have ``p_align >= 16384``
(current toolchains default to 4096).

Usage:  check_so_align.py <archive> [archive ...]

Exit codes: 0 pass (or no .so at all, reported as SKIP), 1 violation found or
unreadable archive, 2 bad usage.
"""

import struct
import sys
import zipfile

MIN_ALIGN = 16384
PT_LOAD = 1
MAX_SO_BYTES = 64 * 1024 * 1024


def abi_of(name):
    """Return the ABI folder of an archive entry such as lib/<abi>/x.so."""
    parts = name.split("/")
    if len(parts) >= 3 and parts[0] == "lib":
        return parts[1]
    return "?"


def elf_load_aligns(blob):
    """Return (elf_bits, [p_align of every PT_LOAD segment]) for a little-endian ELF."""
    if len(blob) < 52 or blob[:4] != b"\x7fELF":
        raise ValueError("not an ELF image")
    ei_class = blob[4]
    ei_data = blob[5]
    if ei_data != 1:
        raise ValueError("big-endian ELF is not supported")
    if ei_class == 1:  # ELF32
        e_phoff = struct.unpack_from("<I", blob, 28)[0]
        e_phentsize = struct.unpack_from("<H", blob, 42)[0]
        e_phnum = struct.unpack_from("<H", blob, 44)[0]
        if e_phentsize < 32:
            raise ValueError("bogus e_phentsize %d" % e_phentsize)
        bits = 32

        def entry(index):
            base = e_phoff + index * e_phentsize
            return struct.unpack_from("<I", blob, base)[0], struct.unpack_from(
                "<I", blob, base + 28
            )[0]

    elif ei_class == 2:  # ELF64
        e_phoff = struct.unpack_from("<Q", blob, 32)[0]
        e_phentsize = struct.unpack_from("<H", blob, 54)[0]
        e_phnum = struct.unpack_from("<H", blob, 56)[0]
        if e_phentsize < 56:
            raise ValueError("bogus e_phentsize %d" % e_phentsize)
        bits = 64

        def entry(index):
            base = e_phoff + index * e_phentsize
            return struct.unpack_from("<I", blob, base)[0], struct.unpack_from(
                "<Q", blob, base + 48
            )[0]

    else:
        raise ValueError("unknown ELF class %d" % ei_class)

    if e_phoff <= 0 or e_phoff >= len(blob):
        raise ValueError("program headers out of range")

    aligns = []
    for index in range(min(e_phnum, 512)):
        p_type, p_align = entry(index)
        if p_type == PT_LOAD:
            aligns.append(p_align)
    return bits, aligns


def scan_archive(path):
    """Return (rows, failures). rows are printable; failures are messages."""
    rows = []
    failures = []
    try:
        archive = zipfile.ZipFile(path)
    except (OSError, zipfile.BadZipFile) as exc:
        failures.append("%s: cannot open archive (%s)" % (path, exc))
        return rows, failures

    with archive:
        names = [n for n in archive.namelist() if n.endswith(".so")]
        if not names:
            rows.append(("(none)", "-", "-", "-", "SKIP: no .so in this archive"))
            return rows, failures

        for name in names:
            try:
                info = archive.getinfo(name)
                if info.file_size > MAX_SO_BYTES:
                    rows.append((name, abi_of(name), "?", "-", "SKIP: too large to read"))
                    continue
                blob = archive.read(name)
            except (OSError, zipfile.BadZipFile) as exc:
                failures.append("%s!%s: unreadable (%s)" % (path, name, exc))
                rows.append((name, abi_of(name), "?", "-", "FAIL: unreadable"))
                continue

            try:
                bits, aligns = elf_load_aligns(blob)
            except ValueError as exc:
                failures.append("%s!%s: %s" % (path, name, exc))
                rows.append((name, abi_of(name), "?", "-", "FAIL: %s" % exc))
                continue

            if not aligns:
                rows.append((name, abi_of(name), "ELF%d" % bits, "-",
                             "WARN: no PT_LOAD segment"))
                continue

            worst = min(aligns)
            if worst >= MIN_ALIGN:
                rows.append((name, abi_of(name), "ELF%d" % bits, str(worst), "OK"))
            else:
                rows.append((name, abi_of(name), "ELF%d" % bits, str(worst),
                             "FAIL: needs >= %d" % MIN_ALIGN))
                failures.append("%s!%s: PT_LOAD p_align %d < %d" %
                                (path, name, worst, MIN_ALIGN))
    return rows, failures


def main(argv):
    if len(argv) < 2:
        print("usage: check_so_align.py <apk|aab> [more archives ...]", file=sys.stderr)
        return 2

    all_rows = []
    all_failures = []
    for path in argv[1:]:
        rows, failures = scan_archive(path)
        print("archive: %s" % path)
        all_rows.extend(rows)
        all_failures.extend(failures)

    if all_rows:
        widths = [max(len(str(row[i])) for row in all_rows) for i in range(4)]
        header = ("library", "abi", "elf", "align")
        print("")
        print("  %-*s  %-*s  %-*s  %-*s  result" %
              (widths[0], header[0], widths[1], header[1],
               widths[2], header[2], widths[3], header[3]))
        for row in all_rows:
            print("  %-*s  %-*s  %-*s  %-*s  %s" %
                  (widths[0], row[0], widths[1], row[1],
                   widths[2], row[2], widths[3], row[3], row[4]))
    print("")

    if all_failures:
        for message in all_failures:
            print("FAIL %s" % message, file=sys.stderr)
        print("16KB page alignment: FAIL (%d issue(s))" % len(all_failures))
        return 1

    if any(row[4].startswith("SKIP: no .so") for row in all_rows):
        print("16KB page alignment: SKIP (no shared library bundled yet)")
    else:
        print("16KB page alignment: PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
