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

"""Check that the summary of the gap list agrees with the rows of the list.

The summary of the gap list names every gap in three states: open, partly
fixed and fixed. The rows of the list say the same thing in their own words,
and the two have to agree: the counts of the summary are the counts of the
rows, the names of the summary are the names of the rows, and the total is
the sum of the sections.

The script reads the English and the Chinese list and reports every
disagreement it finds. It ends with the number of problems it found.

    python tools/scripts/check-gap-summary.py [root]

The root is the directory of the project, and it defaults to the directory
that holds the "tools" folder of the script.
"""
from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
LISTS = (
    ("en", os.path.join(ROOT, "docs", "en", "gap-list.md")),
    ("zh", os.path.join(ROOT, "docs", "zh", "gap-list.md")),
)
ROW = re.compile(r"^\| \*\*([A-G]\d+)\*\* \|")
SECTION = re.compile(r"^\| ([A-G])\. ")
TOTAL = re.compile(r"^\| \*\*(?:Total|\u5408\u8ba1)\*\* \|")

# The words that say that a row is closed and the words that say that it is
# closed in part. The Chinese words are written as escapes, so that the file
# stays in the ASCII the sources of the project use.
FIXED = ("Fixed", "fixed", "Closed", "closed",
         "\u5df2\u4fee", "\u5173\u95ed")
PARTLY = ("Partly", "partly", "\u90e8\u5206\u4fee\u590d")


def read(path: str) -> str:
    with open(path, "rb") as handle:
        return handle.read().decode("utf-8")


def cells(line: str) -> list[str]:
    """The cells of a row: a pipe that a cell escapes is not a border."""
    parts: list[str] = []
    current: list[str] = []
    escaped = False
    for character in line.strip().strip("|"):
        if escaped:
            current.append(character)
            escaped = False
        elif character == chr(92):
            current.append(character)
            escaped = True
        elif character == "|":
            parts.append("".join(current).strip())
            current = []
        else:
            current.append(character)
    parts.append("".join(current).strip())
    return parts


def state_of(row: str) -> str:
    """The state of a row, as the last cell of it says it."""
    status = cells(row)[-1]
    if any(marker in status for marker in PARTLY):
        return "partly"
    if any(marker in status for marker in FIXED):
        return "fixed"
    return "open"


def expand(cell: str) -> list[str]:
    """The names of a cell of the summary: "D17 to D174" is a range."""
    match = re.match(r"^\d+ \((.*)\)$", cell)
    if not match:
        # a cell that is only a count names no row
        return []
    body = match.group(1)
    names: list[str] = []
    for part in body.split(","):
        part = part.strip().replace("**", "")
        if not part:
            continue
        span = re.match(r"^([A-G])(\d+) to ([A-G])(\d+)$", part)
        if span:
            for number in range(int(span.group(2)), int(span.group(4)) + 1):
                names.append(span.group(1) + str(number))
        else:
            names.append(part)
    return names


def number_of(cell: str) -> int | None:
    match = re.match(r"^(\d+)", cell)
    return int(match.group(1)) if match else None


def check(language: str, path: str) -> list[str]:
    """The problems of one gap list."""
    text = read(path)
    lines = text.split("\n")
    problems: list[str] = []

    rows: dict[str, str] = {}
    section_of: dict[str, str] = {}
    section = ""
    summary: dict[str, list[str]] = {}
    total: list[str] = []
    for line in lines:
        heading = re.match(r"^## ([A-G])\.", line)
        if heading:
            section = heading.group(1)
            continue
        row = ROW.match(line)
        if row:
            rows[row.group(1)] = line
            section_of[row.group(1)] = section
            continue
        if TOTAL.match(line):
            total = cells(line)
            continue
        if line.startswith("| ") and not line.startswith("|---"):
            parts = cells(line)
            if len(parts) == 4 and SECTION.match(line) and parts[0][1:2] == ".":
                summary[parts[0][0]] = parts

    if not summary:
        return [language + ": the summary table is missing"]
    if not total:
        return [language + ": the total row of the summary is missing"]

    states = {name: state_of(row) for name, row in rows.items()}

    # the counts of every section against the rows of that section
    for letter in sorted(summary):
        parts = summary[letter]
        for index, want in ((1, "open"), (2, "partly"), (3, "fixed")):
            cell = parts[index]
            names = expand(cell)
            count = number_of(cell)
            if count is not None and names and count != len(names):
                problems.append(language + ": the section " + letter
                                + " counts " + str(count) + " " + want
                                + " but names " + str(len(names)))
            rows_here = sorted(n for n in states
                             if section_of.get(n) == letter and states[n] == want)
            if names and sorted(names) != rows_here:
                missing = sorted(set(rows_here) - set(names))
                extra = sorted(set(names) - set(rows_here))
                if missing:
                    problems.append(language + ": the section " + letter
                                    + " does not name the " + want + " rows "
                                    + ", ".join(missing))
                if extra:
                    problems.append(language + ": the section " + letter
                                    + " names the " + want + " rows that are not "
                                    + want + ": " + ", ".join(extra))

    # the total against the sections
    for index, want in ((1, "open"), (2, "partly"), (3, "fixed")):
        summed = 0
        for letter in summary:
            count = number_of(summary[letter][index])
            summed += count or 0
        stated = number_of(total[index])
        if stated is not None and stated != summed:
            problems.append(language + ": the total says " + str(stated)
                            + " " + want + " but the sections sum up to "
                            + str(summed))
    return problems


def main() -> int:
    root = sys.argv[1] if len(sys.argv) > 1 else ROOT
    lists = tuple((language, os.path.join(root, "docs", language, "gap-list.md"))
                  for language in ("en", "zh"))
    problems: list[str] = []
    for language, path in lists:
        if not os.path.isfile(path):
            problems.append(language + ": the gap list is missing at " + path)
            continue
        problems.extend(check(language, path))
    for problem in problems:
        print(problem)
    print("problems: " + str(len(problems)))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
