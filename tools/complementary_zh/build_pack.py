"""Build a standalone Minecraft language resource pack from locally installed shader packs.

Only original Chinese translations and resource-pack metadata are distributed.
No shader programs, original English language files, or shader artwork are bundled.
"""
import argparse
import json
from pathlib import Path
import re
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent


def table(name):
    result = {}
    for line in (HERE / name).read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            key, value = line.split("=", 1)
            result[key] = value
    return result


def collect(paths):
    entries, versions = {}, {}
    for path in paths:
        with zipfile.ZipFile(path) as pack:
            candidates = [n for n in pack.namelist() if n.lower().endswith("shaders/lang/en_us.lang")]
            if len(candidates) != 1:
                raise ValueError(f"Cannot identify English language file: {path}")
            values = {}
            for line in pack.read(candidates[0]).decode("utf-8-sig").splitlines():
                if "=" in line and not line.lstrip().startswith("#"):
                    key, value = line.split("=", 1)
                    values[key.strip()] = value.strip()
            entries.update(values)
            versions[path.name] = list(values)
    return entries, versions


def translate(entries):
    labels, comments = table("labels.tsv"), table("comments.tsv")
    translated, missing = {}, []
    for key, value in entries.items():
        if key.endswith(".comment"):
            base = key.removesuffix(".comment")
            comment_id = base.removeprefix("option.")
            if comment_id in comments:
                text = comments[comment_id]
            elif base.startswith("screen."):
                name = entries.get(base, base.split(".")[-1])
                name = re.sub(r"§[0-9a-fk-or]", "", name).replace(" [*]", "")
                text = "调整“" + labels.get(name, name) + "”相关设置。"
                if base == "screen.BLOCKLIGHT_SETTINGS":
                    text += "开启高级彩色光照后，红绿蓝倍率不会影响多数光源。"
                elif base == "screen.ACT_FEATURES_SETTINGS":
                    text += "需要在性能设置中开启高级彩色光照，且设备支持此功能。"
                elif base == "screen.WATER_WAVE_SETTINGS":
                    text += "需要水风格为 Reimagined＋波纹或 Unbound。"
            else:
                missing.append(key)
                continue
        else:
            plain = re.sub(r"§[0-9a-fk-or]", "", value)
            # Values retain warning markers, numeric settings and color/bold prefixes.
            prefix = re.match(r"^(?:§[0-9a-fk-or])+", value)
            decoration = " ".join(re.findall(r"\[[*+\-]\]", plain))
            clean = re.sub(r"\s*\[[*+\-]\]", "", plain).strip()
            if clean.startswith("-") and clean.endswith("-") and not re.fullmatch(r"-?\d+(?:\.\d+)?", clean):
                clean = clean[1:-1]
            if clean in labels:
                text = labels[clean]
            elif re.fullmatch(r"\d+ Chunks", clean):
                text = clean.split()[0] + " 区块"
            elif clean == "" or key.startswith("prefix.") or re.fullmatch(r"[+\-]?\d+(?:\.\d+)?(?:x|%)?", clean):
                text = clean
            else:
                missing.append(key + "=" + clean)
                continue
            text = (prefix.group() if prefix else "") + text
            if decoration:
                text += " §e" + decoration + "§r"
        # Minecraft I18n.get applies String.format even without arguments. Fullwidth percent signs
        # preserve readable percentages without treating 100% or 100% Mirror as a format directive.
        translated[key] = text.replace("%", "％")
    if missing:
        raise ValueError("Untranslated entries:\n" + "\n".join(missing))
    return translated


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("packs", nargs="+", type=Path)
    args = parser.parse_args()
    entries, versions = collect(args.packs)
    translated = translate(entries)
    out = ROOT / "build/resourcepacks"
    out.mkdir(parents=True, exist_ok=True)
    target = out / "Complementary-Settings-zh_CN-MC1.21.1-v1.0.zip"
    metadata = {"pack": {"pack_format": 34, "description": "§bComplementary 设置汉化§r\n简体中文 · Reimagined / Unbound r5.9.3–r5.10.1"}}
    with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_DEFLATED) as pack:
        pack.writestr("pack.mcmeta", json.dumps(metadata, ensure_ascii=False, indent=2))
        # Minecraft loads language namespaces before Iris falls back to shaderpack .lang entries.
        pack.writestr("assets/minecraft/lang/zh_cn.json", json.dumps(translated, ensure_ascii=False, indent=2))
        pack.writestr("README.txt", (HERE / "README.md").read_text(encoding="utf-8"))
    report = {"translation_count": len(translated), "covered_versions": {k: len(v) for k, v in versions.items()},
              "coverage": {k: len(set(v) & translated.keys()) / len(v) for k, v in versions.items()}}
    (out / "Complementary-Settings-zh_CN-coverage.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"zip": str(target), **report}, ensure_ascii=True, indent=2))


if __name__ == "__main__":
    main()
