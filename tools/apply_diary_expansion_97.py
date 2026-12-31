"""Apply hand-written follow-up entries to the 97 two-page Xingying diaries."""

from pathlib import Path
import json
import re

from opencc import OpenCC

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/endbound_ember"
SOURCE = ASSETS / "sorceress_diaries.json"
PREFIX = "book.endbound_ember.sorceress_diary."


def read_rows():
    rows = {}
    for line in (ROOT / "tools/diary_expansion_97.tsv").read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        cols = line.split("|")
        if len(cols) != 5 or cols[0] in rows:
            raise ValueError(f"Invalid diary row: {line[:80]}")
        rows[cols[0]] = cols[1:]
    return rows


def replace_value(raw, key, old, new):
    label = json.dumps(key, ensure_ascii=False)
    old_value = json.dumps(old, ensure_ascii=False)
    new_value = json.dumps(new, ensure_ascii=False)
    pattern = rf"({re.escape(label)}\s*:\s*){re.escape(old_value)}(?=,)"
    result, count = re.subn(pattern, lambda match: match[1] + new_value, raw, count=1)
    if count != 1:
        raise ValueError(f"Cannot replace {key}")
    return result


def apply():
    rows = read_rows()
    raw = SOURCE.read_text(encoding="utf-8")
    entries = json.loads(raw)
    pending = {entry["id"] for entry in entries if entry["pages"] == 2}
    if pending != rows.keys() or len(pending) != 97:
        raise ValueError(f"Unexpected diary list: missing {pending - rows.keys()}, extra {rows.keys() - pending}")

    for entry in entries:
        if entry["id"] not in pending:
            continue
        name = re.escape(entry["id"])
        page_pattern = rf'("id": "{name}"[\s\S]*?"pages": )2'
        raw, count = re.subn(page_pattern, r"\g<1>4", raw, count=1)
        if count != 1:
            raise ValueError(f"Cannot update page count for {entry['id']}")
        text_pattern = rf'("id": "{name}"[\s\S]*?"text": \[\n)([\s\S]*?)(\n    \])'
        match = re.search(text_pattern, raw)
        if not match or len(json.loads("[" + match[2] + "]")) != 2:
            raise ValueError(f"Cannot update text for {entry['id']}")
        extra = ",\n" + ",\n".join(
            "      " + json.dumps(text, ensure_ascii=False) for text in rows[entry["id"]][:2]
        )
        raw = raw[: match.end(2)] + extra + raw[match.end(2) :]
    SOURCE.write_text(raw, encoding="utf-8")

    for language, converter in (
        ("zh_cn", None),
        ("zh_tw", OpenCC("s2twp")),
        ("zh_hk", OpenCC("s2hk")),
        ("en_us", None),
    ):
        path = ASSETS / "lang" / f"{language}.json"
        raw = path.read_text(encoding="utf-8")
        existing = json.loads(raw)
        for entry in entries:
            if entry["id"] not in pending:
                continue
            base = PREFIX + entry["id"] + "."
            first, second = rows[entry["id"]][:2] if language != "en_us" else rows[entry["id"]][2:]
            if converter:
                first, second = converter.convert(first), converter.convert(second)
            headings = ("×月×日\n", "×月×日·续记\n", "次日\n", "离开前\n")
            if language == "en_us":
                headings = ("X/X\n", "X/X, continued\n", "The next day\n", "Before leaving\n")
            for page in (1, 2):
                key = base + str(page)
                if key not in existing:
                    raise ValueError(f"Missing original page: {language} {key}")
                raw = replace_value(raw, key, existing[key], headings[page - 1] + existing[key])
            label = json.dumps(base + "2", ensure_ascii=False)
            match = re.search(rf"(?m)^[ \t]*{re.escape(label)}\s*:\s*.*,$", raw)
            if not match:
                raise ValueError(f"Cannot locate second page: {language} {entry['id']}")
            indent = re.match(r"[ \t]*", match[0])[0]
            addition = "".join(
                "\n" + indent + json.dumps(base + str(page), ensure_ascii=False) + ": "
                + json.dumps(headings[page - 1] + text, ensure_ascii=False) + ","
                for page, text in ((3, first), (4, second))
            )
            raw = raw[: match.end()] + addition + raw[match.end() :]
        updated = json.loads(raw)
        if len(updated) != len(existing) + 2 * len(pending):
            raise ValueError(f"Unexpected translations in {language}")
        path.write_text(raw, encoding="utf-8")


if __name__ == "__main__":
    apply()
