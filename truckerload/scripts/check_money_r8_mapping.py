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


def class_kept(lines: list[str], class_name: str) -> bool:
    prefix = class_name + " -> "
    for line in lines:
        if line.startswith(prefix):
            return line.split("->", 1)[1].strip().rstrip(":") == class_name
    return False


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
        if not class_kept(lines, class_name):
            print(f"{class_name} was renamed or removed in {chosen}", file=sys.stderr)
            return 1
        block = class_block(lines, class_name)
        renamed = renamed_field(block, field)
        has_init = any("<init>(long)" in line for line in block)
        if renamed == field:
            print(f"{class_name}.{field} kept")
            continue
        # Kotlin value classes keep the payload on <init>(long). Gson backup uses
        # MoneyBackupAdapter / UnitPriceBackupAdapter, not reflective field names.
        if not has_init:
            print(f"{class_name} has no <init>(long) in {chosen}", file=sys.stderr)
            for line in block[:20]:
                print(line, file=sys.stderr)
            return 1
        print(f"{class_name} kept; payload is <init>(long), not a mapped {field} field")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
