#!/usr/bin/env python3
"""Генерирует version.json для релиза RealLyVisuals.

Использование:
  python scripts/make_version_json.py --release-dir release --tag v1.0.0 --repo user/RealLyVisuals
"""
import argparse
import glob
import hashlib
import json
import os


def sha256(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--release-dir", required=True)
    ap.add_argument("--tag", required=True)
    ap.add_argument("--repo", required=True)
    ap.add_argument("--mc", default="1.21.11")
    args = ap.parse_args()

    base = f"https://github.com/{args.repo}/releases/download/{args.tag}"
    jar_name = "mukhosransk.jar"
    jar = os.path.join(args.release_dir, jar_name)
    if not os.path.exists(jar):
        raise SystemExit(jar_name + " не найден в " + args.release_dir)

    modules = []
    for path in sorted(glob.glob(os.path.join(args.release_dir, "module-*.jar"))):
        name = os.path.basename(path)
        modules.append({
            "name": name,
            "url": f"{base}/{name}",
            "sha256": sha256(path),
        })

    manifest = {
        "version": args.tag.lstrip("v"),
        "mc": args.mc,
        "loader": "fabric",
        "jar": {
            "name": jar_name,
            "url": f"{base}/{jar_name}",
            "sha256": sha256(jar),
        },
        "modules": modules,
    }
    out = os.path.join(args.release_dir, "version.json")
    with open(out, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
    print("written", out)
    print(json.dumps(manifest, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
