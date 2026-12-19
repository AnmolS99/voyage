"""Validate bundled announcements. Pass --new only when preparing a new sheet."""

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
NEWS = ROOT / "shared/data/whats-new"
sys.path.insert(0, str(ROOT / ".claude/skills/store-screenshots/scripts"))
from version import ANDROID_VERSION, GRADLE, PBXPROJ, ios_version


def require(condition, message):
    if not condition:
        raise ValueError(message)


def number(value):
    require(isinstance(value, str) and re.fullmatch(r"[0-9]+\.[0-9]+(?:\.[0-9]+)?", value), f"Invalid version {value!r}")
    parts = tuple(map(int, value.split(".")))
    return parts if len(parts) == 3 else parts + (0,)


def fields(obj, required, optional=()):
    require(isinstance(obj, dict) and set(required) <= obj.keys() <= set(required) | set(optional),
            f"Expected {required} with optional {optional}, got {obj!r}")
    for key in obj.keys() & {"title", "body", "alt", "poster", "video", "icon"}:
        require(isinstance(obj[key], str) and obj[key].strip(), f"Empty or invalid {key}")


def validate(data, versions, new=False, folder=NEWS):
    fields(data, ["version", "features", "fixes"], ["media"])
    release = number(data["version"])
    visible = set()
    for group in ("features", "fixes"):
        require(isinstance(data[group], list), f"{group} must be an array")
        for item in data[group]:
            fields(item, ["title", "body"] if group == "features" else ["body"], ["icon", "platforms"])
            targets = item.get("platforms", ["ios", "android"])
            require(isinstance(targets, list) and targets and all(t in ("ios", "android") for t in targets),
                    f"Invalid platforms {targets!r}")
            visible.update(targets)
            require(item.get("icon", "sparkles") in ("route", "reveal", "sparkles"), f"Unknown icon in {item}")
    for platform, installed in versions.items():
        require(platform in visible, f"Empty announcement for {platform}")
        require(release <= number(installed), f"Future announcement for {platform} {installed}")
        require(not new or release == number(installed), f"Expected new announcement for {platform} {installed}")

    assets = {"release.json"}
    if "media" in data:
        media = data["media"]
        fields(media, ["alt", "poster"], ["video"])
        require(data["features"], "Media requires a lead feature")
        for key, extensions in (("poster", (".png", ".webp", ".jpg")), ("video", (".mp4",))):
            if key not in media:
                continue
            name = media[key]
            require(re.fullmatch(r"[a-zA-Z0-9_-]+\.[a-z0-9]+", name) and name.endswith(extensions), f"Invalid {key} {name}")
            path = folder / name
            require(path.is_file() and not path.is_symlink() and path.stat().st_size, f"Missing or empty {name}")
            assets.add(name)
    unused = {p.name for p in folder.iterdir() if not p.name.startswith(".")} - assets
    require(not unused, f"Unused bundled files {unused}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--new", action="store_true")
    parser.add_argument("--platform", choices=["ios", "android"])
    args = parser.parse_args()
    versions = {"ios": ios_version(PBXPROJ.read_text()), "android": ANDROID_VERSION.search(GRADLE.read_text())[2]}
    if args.platform:
        versions = {args.platform: versions[args.platform]}
    data = json.loads((NEWS / "release.json").read_text())
    validate(data, versions, args.new)
    print(f"Validated What’s new {data['version']} for {versions}")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError) as error:
        sys.exit(str(error))
