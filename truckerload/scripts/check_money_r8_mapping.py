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
    found = [path for path in root.rglob("mapping.txt") if path.is_file()]

    def rank(path: Path) -> tuple[int, int]:
        text = str(path).replace("\\", "/")
        preferred = 0 if "outputs/mapping" in text and "Compose" not in text else 1
        return (preferred, -path.stat().st_size)

    return sorted(found, key=rank)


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


def renamed_field(block: list[str], field: str) -> str | None:
    for line in block:
        if "->" not in line:
            continue
        left, right = line.split("->", 1)
        token = left.strip().split()[-1].split(":")[0]
        if token != field:
            continue
        return right.strip().split()[0].split(":")[0]
    return None


def main() -> int:
    root = Path(sys.argv[1] if len(sys.argv) > 1 else "app/build")
    maps = mapping_files(root)
    if not maps:
        print(f"mapping.txt not found under {root}", file=sys.stderr)
        return 1
    chosen = maps[0]
    lines = chosen.read_text(encoding="utf-8", errors="replace").splitlines()
    print(f"using {chosen}")
    for class_name, field in REQUIRED:
        block = class_block(lines, class_name)
        if not block:
            print(f"{class_name} missing from {chosen}", file=sys.stderr)
            return 1
        renamed = renamed_field(block, field)
        if renamed is None:
            print(f"{class_name}.{field} missing from {chosen}", file=sys.stderr)
            print("nearby lines:", file=sys.stderr)
            for line in block[:12]:
                print(line, file=sys.stderr)
            return 1
        if renamed != field:
            print(f"{class_name}.{field} renamed to {renamed}", file=sys.stderr)
            return 1
        print(f"{class_name}.{field} kept")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
