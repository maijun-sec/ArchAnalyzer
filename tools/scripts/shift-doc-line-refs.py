#!/usr/bin/env python3
# Copyright (c) 2026 maijun
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.

"""Keep the line references of the documents in step with the sources.

Adding the MIT header puts 22 lines in front of every source file, so every
"File.java:123" in the documents points 22 lines too low. This script walks
the documents and moves the references back onto the code they talk about.

A bare reference - a colon and a number between backticks - belongs to the
file that the same row names, so the file of the current row is remembered
while the row is rewritten.
"""
from __future__ import annotations

import os
import re
import sys

TICK = chr(96)
SOURCE_SUFFIXES = (".java", ".js", ".py")
NAMED = re.compile(r"([A-Za-z0-9_]+\.(?:java|js|py)):(\d+)(?:-(\d+))?")
BARE = re.compile(TICK + r":(\d+)(?:-(\d+))?" + TICK)


def read(path: str) -> list[str]:
    with open(path, "rb") as handle:
        return handle.read().decode("utf-8").split("\n")


def header_shift(path: str) -> int:
    """The lines the licence header put in front of the original content."""
    lines = read(path)
    start = 1 if lines and lines[0].startswith("#!") else 0
    index = start
    while index < len(lines) and (lines[index].startswith("/*")
                                  or lines[index].startswith(" *")
                                  or lines[index].strip() == ""):
        index += 1
    return index - start


def shifts(root: str) -> dict[str, int]:
    found: dict[str, int] = {}
    for current, directories, names in os.walk(root):
        directories[:] = [d for d in directories if d not in {"target", "node_modules", ".git"}]
        for name in names:
            if not name.endswith(SOURCE_SUFFIXES):
                continue
            path = os.path.join(current, name)
            found.setdefault(name, header_shift(path))
    return found


def shift_line(line: str, table: dict[str, int]) -> str:
    context = None

    def named(match: re.Match) -> str:
        nonlocal context
        name = match.group(1)
        context = name
        move = table.get(name, 0)
        first = int(match.group(2)) + move
        if match.group(3) is None:
            return name + ":" + str(first)
        return name + ":" + str(first) + "-" + str(int(match.group(3)) + move)

    def bare(match: re.Match) -> str:
        move = table.get(context, 0) if context else 0
        first = int(match.group(1)) + move
        if match.group(2) is None:
            return TICK + ":" + str(first) + TICK
        return TICK + ":" + str(first) + "-" + str(int(match.group(2)) + move) + TICK

    line = NAMED.sub(named, line)
    line = BARE.sub(bare, line)
    return line


def main() -> int:
    root = sys.argv[1] if len(sys.argv) > 1 else os.getcwd()
    table = shifts(root)
    changed = 0
    for current, directories, names in os.walk(os.path.join(root, "docs")):
        directories[:] = [d for d in directories if d not in {"target", "node_modules"}]
        for name in names:
            if not name.endswith(".md"):
                continue
            path = os.path.join(current, name)
            lines = read(path)
            rewritten = [shift_line(line, table) for line in lines]
            if rewritten != lines:
                with open(path, "wb") as handle:
                    handle.write("\n".join(rewritten).encode("utf-8"))
                changed += 1
                print("shifted " + os.path.relpath(path, root))
    print("documents changed: " + str(changed))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
