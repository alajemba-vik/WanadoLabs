#!/usr/bin/env python3
"""Rebuilds firebase/public/packs/manifest.json from the pack folders (sizes and SHA-256 of every file),
and copies the packs into the app's bundled resources so the app also runs with no server.
Run after changing any pack file:  python3 tools/build_packs.py"""
import hashlib, json, os, shutil

HERE = os.path.dirname(os.path.abspath(__file__))
PACKS = os.path.join(HERE, "..", "firebase", "public", "packs")
BUNDLED = os.path.join(HERE, "..", "shared", "src", "commonMain", "composeResources", "files", "packs")
REQUIRES = {"core": []}

packs = []
for pack_id in sorted(os.listdir(PACKS)):
    folder = os.path.join(PACKS, pack_id)
    if not os.path.isdir(folder): continue
    versions = sorted((int(v) for v in os.listdir(folder) if v.isdigit()))
    if not versions: continue
    version = versions[-1]
    base = os.path.join(folder, str(version))
    files = []
    for root, _, names in os.walk(base):
        for n in sorted(names):
            if n.startswith("."): continue
            full = os.path.join(root, n)
            data = open(full, "rb").read()
            files.append({"path": os.path.relpath(full, base).replace(os.sep, "/"), "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()})
    files.sort(key=lambda f: f["path"])
    packs.append({"id": pack_id, "version": version, "requires": REQUIRES.get(pack_id, ["core"]), "bytes": sum(f["bytes"] for f in files), "files": files})

json.dump({"schema": 1, "packs": packs}, open(os.path.join(PACKS, "manifest.json"), "w"), indent=1)
# Bundle only what the manifest lists (each pack's current version folder). Loose folders beside a
# version folder are never served by the manifest, so copying them would only bloat the app.
shutil.rmtree(BUNDLED, ignore_errors=True)
os.makedirs(BUNDLED)
shutil.copy(os.path.join(PACKS, "manifest.json"), BUNDLED)
for p in packs:
    shutil.copytree(os.path.join(PACKS, p["id"], str(p["version"])), os.path.join(BUNDLED, p["id"], str(p["version"])))
for p in packs: print(f"{p['id']:16} v{p['version']}  {len(p['files']):3} files  {p['bytes'] / 1024:8.1f} KB")
