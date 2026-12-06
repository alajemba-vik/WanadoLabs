#!/usr/bin/env python3
"""Rebuilds firebase/public/packs/manifest.json from the pack folders (size and SHA-256 of every
file), and copies the packs into the app's bundled resources so the app also runs with no server.

Run after changing any pack file:  python3 tools/build_packs.py
"""

import hashlib
import json
import shutil
from pathlib import Path

from labkit import PACKS_DIR, REPO_DIR, read_json
from layout_check import check as check_layout

BUNDLED_DIR = REPO_DIR / "shared" / "src" / "commonMain" / "composeResources" / "files" / "packs"
MANIFEST = "manifest.json"
MANIFEST_SCHEMA = 1
CORE_PACK = "core"
"""Every other pack needs the core pack (the catalog and part texts) first."""


def latest_version(pack_dir: Path) -> int | None:
    """The highest numbered version folder of a pack, or None if it has none."""
    versions = [
        int(child.name) for child in pack_dir.iterdir() if child.is_dir() and child.name.isdigit()
    ]
    return max(versions, default=None)


def describe_file(path: Path, version_dir: Path) -> dict:
    data = path.read_bytes()
    return {
        "path": path.relative_to(version_dir).as_posix(),
        "bytes": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
    }


def describe_pack(pack_id: str, version: int) -> dict:
    """The manifest entry of one pack: every file of its version folder except hidden ones."""
    version_dir = PACKS_DIR / pack_id / str(version)
    files = sorted(
        (
            describe_file(path, version_dir)
            for path in version_dir.rglob("*")
            if path.is_file() and not path.name.startswith(".")
        ),
        key=lambda entry: entry["path"],
    )
    return {
        "id": pack_id,
        "version": version,
        "requires": [] if pack_id == CORE_PACK else [CORE_PACK],
        "bytes": sum(entry["bytes"] for entry in files),
        "files": files,
    }


def describe_packs() -> list[dict]:
    packs = []
    for pack_dir in sorted(PACKS_DIR.iterdir()):
        if not pack_dir.is_dir():
            continue
        version = latest_version(pack_dir)
        if version is None:
            print(f"skipped {pack_dir.name}: no version folder")
            continue
        packs.append(describe_pack(pack_dir.name, version))
    return packs


def bundle(packs: list[dict]) -> None:
    """Copies the manifest and each pack's current version folder into the app. Loose folders beside
    a version folder are never served by the manifest, so copying them would only bloat the app."""
    shutil.rmtree(BUNDLED_DIR, ignore_errors=True)
    BUNDLED_DIR.mkdir(parents=True)
    shutil.copy(PACKS_DIR / MANIFEST, BUNDLED_DIR)
    for pack in packs:
        version = str(pack["version"])
        shutil.copytree(PACKS_DIR / pack["id"] / version, BUNDLED_DIR / pack["id"] / version)


def check_layouts(packs: list[dict]) -> None:
    """Refuses to build when a lab plugs a part into a hole hidden under another part's body."""
    problems = []
    for pack in packs:
        version_dir = PACKS_DIR / pack["id"] / str(pack["version"])
        for lab_file in sorted(version_dir.glob("labs/*.json")):
            lab = read_json(lab_file)
            problems += [f"{lab['id']}: {problem}" for problem in check_layout(lab)]
    if problems:
        raise SystemExit("Parts under another part's body:\n" + "\n".join(problems))


def main() -> None:
    packs = describe_packs()
    check_layouts(packs)
    manifest = {"schema": MANIFEST_SCHEMA, "packs": packs}
    (PACKS_DIR / MANIFEST).write_text(json.dumps(manifest, indent=1), encoding="utf-8")
    bundle(packs)
    for pack in packs:
        size_kb = pack["bytes"] / 1024
        file_count = len(pack["files"])
        print(f"{pack['id']:16} v{pack['version']}  {file_count:3} files  {size_kb:8.1f} KB")


if __name__ == "__main__":
    main()
