#!/usr/bin/env python3
"""Fail when a copy of a music source script shows up in the repository.

Rule of the project: source scripts are supplied by the user at runtime from
outside the repo.  They must never be committed, bundled into the APK or
referenced from build configuration.

Detected:
  * any tracked path inside an ``_lxsrc`` folder (any level)
  * any tracked ``*.lxmc`` file (LX Music's packed script container)
  * any ``*.js/.mjs/.cjs/.lxmc`` file whose text contains LX host-script markers
  * any text file mentioning the author name of the bundled source

The author name is written with \\u escapes so that this checker never matches
its own source code.

Usage:  check_no_source_scripts.py        (run from the repository root)

Exit codes: 0 clean, 1 violations found, 2 could not enumerate files.
"""

import os
import subprocess
import sys

AUTHOR = "\u516d\u97f3"  # author name of the distributed source script
MARKERS = ("EVENT_NAMES", "currentScriptInfo", "lx.send(", "lx.on(")
SCRIPT_EXTS = (".js", ".mjs", ".cjs", ".lxmc")
BANNED_DIR = "_lxsrc"
MAX_TEXT_BYTES = 8 * 1024 * 1024
SKIP_DIRS = {".git", ".gradle", "build", "node_modules", "build-out"}
BINARY_EXTS = (".png", ".jpg", ".jpeg", ".webp", ".gif", ".jar", ".apk", ".aab",
               ".ap_", ".dex", ".class", ".so", ".zip", ".ttf", ".otf", ".ico")


def tracked_files():
    """Tracked files via git; fall back to a directory walk outside a checkout."""
    try:
        result = subprocess.run(["git", "ls-files", "-z"], stdout=subprocess.PIPE,
                                stderr=subprocess.DEVNULL, check=True)
    except (OSError, subprocess.CalledProcessError):
        return walk_files()
    names = result.stdout.decode("utf-8", "replace").split("\0")
    return [name for name in names if name]


def walk_files():
    found = []
    for root, dirs, files in os.walk("."):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for name in files:
            path = os.path.join(root, name)
            found.append(os.path.relpath(path, ".").replace(os.sep, "/"))
    return found


def read_text(path):
    """Return decoded text, or None for binary/unreadable/too large files."""
    try:
        if os.path.getsize(path) > MAX_TEXT_BYTES:
            return None
        with open(path, "rb") as handle:
            blob = handle.read()
    except OSError:
        return None
    if b"\0" in blob[:4096]:
        return None
    return blob.decode("utf-8", "ignore")


def offending_path(name):
    parts = name.split("/")
    if BANNED_DIR in parts[:-1] or any(p.startswith(BANNED_DIR) for p in parts[:-1]):
        return "inside an %s folder" % BANNED_DIR
    return None


def main():
    names = tracked_files()
    if not names:
        print("guard: FAIL could not list repository files", file=sys.stderr)
        return 2

    violations = []
    for name in names:
        reason = offending_path(name)
        if reason:
            violations.append("%s: %s (source scripts stay outside the repo)" % (name, reason))
            continue

        lowered = name.lower()
        if lowered.endswith(".lxmc"):
            violations.append("%s: packed LX script must never be committed" % name)
            continue

        if lowered.endswith(BINARY_EXTS):
            continue

        text = read_text(name)
        if text is None:
            continue

        if lowered.endswith(SCRIPT_EXTS):
            for marker in MARKERS:
                if marker in text:
                    violations.append("%s: LX host-script marker %r found" % (name, marker))
                    break

        if AUTHOR in text:
            violations.append("%s: mentions the bundled source author name" % name)

    print("guard: scanned %d tracked file(s)" % len(names))
    if violations:
        for item in violations:
            print("FAIL %s" % item, file=sys.stderr)
        print("source-script guard: FAIL (%d violation(s))" % len(violations))
        return 1
    print("source-script guard: PASS (no source script in the repository)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
