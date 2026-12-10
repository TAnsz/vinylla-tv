#!/usr/bin/env python3
"""Report the native ABIs bundled in an APK/AAB.

Usage: report_abis.py <archive> [<archive> ...]

Information only: this never fails a build because of the reported ABIs.
It fails only when an archive cannot be read as a zip file.

motivation: the test phone is arm64-v8a while the TV (MiTV-ASSU0) only runs
armeabi-v7a, so `abiFilters` has to keep both. This step makes the actual
content of every build visible in the CI log.
"""

from __future__ import annotations

import sys
import zipfile
from collections import Counter

PREFIX = "lib/"


def abis_of(names: list[str]) -> Counter:
    counter: Counter = Counter()
    for name in names:
        if not name.startswith(PREFIX):
            continue
        parts = name.split("/")
        if len(parts) < 3:
            continue
        abi, leaf = parts[1], parts[-1]
        if leaf.endswith(".so") and len(leaf) > 3:
            counter[abi] += 1
    return counter


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print("usage: report_abis.py <apk|aab> [<apk|aab> ...]", file=sys.stderr)
        return 2

    status = 0
    for path in argv[1:]:
        print(f"=== {path}")
        try:
            with zipfile.ZipFile(path) as archive:
                counter = abis_of(archive.namelist())
        except (OSError, zipfile.BadZipFile) as exc:
            print(f"  ERROR: cannot read archive: {exc}", file=sys.stderr)
            status = 1
            continue

        if not counter:
            print("  no native libraries bundled (no lib/<abi>/*.so)")
            print("  bundled ABIs: (none)")
            continue

        for abi in sorted(counter):
            print(f"  {abi}: {counter[abi]} .so")
        print(f"  bundled ABIs: {', '.join(sorted(counter))}")
        missing = [abi for abi in ("arm64-v8a", "armeabi-v7a") if abi not in counter]
        if missing:
            print(f"  note: expected ABI(s) not present yet: {', '.join(missing)}")

    return status


if __name__ == "__main__":
    sys.exit(main(sys.argv))
