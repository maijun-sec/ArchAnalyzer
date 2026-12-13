#!/usr/bin/env python3
"""Put the MIT licence header on the sources of the project.

The header follows the style of the sibling project maijun-sec/Plumb: a block
comment with the copyright line, the permission notice and the warranty
disclaimer, placed right above the package declaration of the file.

The script is idempotent: a file that already carries the notice is left
alone. Files that are not ours are never touched - the vendored ANTLR grammar
of the Go frontend keeps its own BSD-3 notice, and the sample programs under
src/test/resources are analysis input, not code of this project.
"""
from __future__ import annotations

import os
import sys

MIT_MARKER = "Permission is hereby granted" + ", free of charge"

BODY = [
    "Copyright (c) 2026 maijun",
    "",
    "Permission is hereby granted, free of charge, to any person obtaining a copy",
    "of this software and associated documentation files (the \"Software\"), to deal",
    "in the Software without restriction, including without limitation the rights",
    "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell",
    "copies of the Software, and to permit persons to whom the Software is",
    "furnished to do so, subject to the following conditions:",
    "",
    "The above copyright notice and this permission notice shall be included in all",
    "copies or substantial portions of the Software.",
    "",
    "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR",
    "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,",
    "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE",
    "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER",
    "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,",
    "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE",
    "SOFTWARE.",
]

MODULES = [
    "arch-analyzer-core",
    "arch-analyzer-java",
    "arch-analyzer-cxx",
    "arch-analyzer-python",
    "arch-analyzer-typescript",
    "arch-analyzer-arkts",
    "arch-analyzer-kotlin",
    "arch-analyzer-go",
]

SKIP_PARTS = {"target", "node_modules", "test", "resources"}


def targets(root: str) -> list[str]:
    """Every file of the project that carries the header."""
    found: list[str] = []
    for module in MODULES:
        base = os.path.join(root, module)
        for current, directories, names in os.walk(base):
            directories[:] = [d for d in directories if d not in {"target", "node_modules"}]
            for name in names:
                path = os.path.join(current, name)
                relative = os.path.relpath(path, root).replace(os.sep, "/")
                if relative.endswith("/src/main/java") or relative.endswith("/src/test/java"):
                    continue
                if "/src/main/java/" in relative or "/src/test/java/" in relative:
                    if name.endswith(".java"):
                        found.append(path)
                    continue
                if "/src/main/resources/" in relative:
                    if name.endswith((".js", ".py", ".yml")):
                        found.append(path)
                    continue
    scripts = os.path.join(root, "tools", "scripts")
    if os.path.isdir(scripts):
        for name in sorted(os.listdir(scripts)):
            if name.endswith((".py", ".ps1")):
                found.append(os.path.join(scripts, name))
    return sorted(found)


def header_for(path: str) -> list[str]:
    """The header lines in the comment style of the file."""
    if path.endswith((".py", ".yml")):
        return [("# " + line).rstrip() for line in BODY]
    if path.endswith(".ps1"):
        lines = ["<#"]
        lines += [" " + line for line in BODY]
        lines.append("#>")
        return lines
    lines = ["/*"]
    lines += [(" * " + line).rstrip() for line in BODY]
    lines.append(" */")
    return lines


def insertion_point(lines: list[str], path: str) -> int:
    """The line the header goes in front of."""
    if path.endswith(".java"):
        for index, line in enumerate(lines):
            if line.startswith("package "):
                return index
        return 0
    index = 0
    if lines and lines[0].startswith("#!"):
        index = 1
    return index


def apply(path: str, dry_run: bool) -> str:
    with open(path, "rb") as handle:
        raw = handle.read()
    text = raw.decode("utf-8")
    if MIT_MARKER in text:
        return "skip"
    newline = "\r\n" if "\r\n" in text else "\n"
    lines = text.split(newline)
    index = insertion_point(lines, path)
    header = header_for(path)
    result = lines[:index] + header + [""] + lines[index:]
    if dry_run:
        return "would"
    with open(path, "wb") as handle:
        handle.write(newline.join(result).encode("utf-8"))
    return "added"


def main() -> int:
    dry_run = "--dry-run" in sys.argv
    root = sys.argv[1] if len(sys.argv) > 1 and not sys.argv[1].startswith("-") else os.getcwd()
    counts = {"added": 0, "would": 0, "skip": 0}
    for path in targets(root):
        outcome = apply(path, dry_run)
        counts[outcome] += 1
        if outcome != "skip":
            print(f"{outcome:5} {os.path.relpath(path, root)}")
    print(f"added={counts['added']} would={counts['would']} already={counts['skip']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
