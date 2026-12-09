#!/usr/bin/env python3
"""Fail if a minified release mapping renames Gson backup value-class fields.

BackupDataCodec writes Money.cents and UnitPrice.thousandths by name. R8 must
keep those names. This does not import a backup inside the release APK; a
device export/import of a release AAB is still required.
"""

from __future__ import annotations

import sys
from pathlib import Path

REQUIRED = (
    ("com.truckerload.domain.money.Money", "cents"),
    ("com.truckerload.domain.money.UnitPrice", "thousandths"),
)


def mapping_files(root: Path) -> list[Path]:
    return sorted(root.rglob("mapping.txt"))


def class_block(lines: list[str], class_name: str) -> list[str]:
    start = None
    for index, line in enumerate(lines):
        if line.startswith(class_name + " ->"):
            start = index + 1
            break
    if start is None:
        return []
    block: list[str] = []
    for line in lines[start:]:
        if line.startswith("#"):
            continue
        if line and not line.startswith((" ", "\t")):
            break
        block.append(line)
    return block


def field_renamed_to(block: list[str], field: str) -> str | None:
    needle = f" {field} -> "
    for line in block:
        if needle not in line:
            continue
        return line.split("->", 1)[1].strip()
    return None


def main() -> int:
    root = Path(sys.argv[1] if len(sys.argv) > 1 else "app/build")
    maps = mapping_files(root)
    if not maps:
        print(f"mapping.txt not found under {root}", file=sys.stderr)
        return 1
    text = maps[0].read_text(encoding="utf-8", errors="replace")
    lines = text.splitlines()
    for class_name, field in REQUIRED:
        block = class_block(lines, class_name)
        if not block:
            print(f"{class_name} missing from {maps[0]}", file=sys.stderr)
            return 1
        renamed = field_renamed_to(block, field)
        if renamed is None:
            print(f"{class_name}.{field} missing from {maps[0]}", file=sys.stderr)
            return 1
        if renamed != field:
            print(f"{class_name}.{field} renamed to {renamed}", file=sys.stderr)
            return 1
        print(f"{class_name}.{field} kept")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
