"""Prepare seekable, bounded-size dictionary pages using only the Python stdlib."""
import csv
import hashlib
import json
import os
import re
import struct
import subprocess
import unicodedata
import zlib
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "work/data"
OUT = ROOT / "app/build/dictionary"
IPA = "open-dict-data/ipa-dict/972cd67dd5f96bc5660e28070cde26e3928abcd7/data"
EC = "skywind3000/ECDICT/39cfb9672c0906b63569e0453c2e6abfb9ab182a"
FILES = {
    "ecdict.csv": (EC, "d1ecbdf9ee2b920afb6f430ca6b6bb9f559588cf0dff86e04bd255f9390843cc"),
    "en_UK.txt": (IPA, "221394caef0cf723b4f2df81a98ac33191293257b88aed5b1fb89466d3a0dc77"),
    "en_US.txt": (IPA, "2af6f154a5c363275f052d1f85acedef38ed185ca9745aa4314be77f6b70de67"),
}
PAGE = 64
HAN = re.compile(r"[\u3400-\u9fff]")
SPLIT = re.compile(r"[,，；;、\n]")
LABEL = re.compile(r"^(?:\[[^\]]{1,12}\]\s*|[a-z&.]{1,12}\.\s*)+")
SIMPLE = re.compile("[a-z]{2,28}")
SPACE = re.compile(r"\s+")


def digest(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def fetch():
    CACHE.mkdir(parents=True, exist_ok=True)
    for name, (repo, expected) in FILES.items():
        path = CACHE / name
        if path.exists() and digest(path) == expected:
            continue
        urls = [f"https://raw.githubusercontent.com/{repo}/{name}"]
        if name == "ecdict.csv":
            urls.append("https://api.github.com/repos/skywind3000/ECDICT/git/blobs/0e527e22e0e0d22f012b0ed251a8dddd5891773b")
        for url in urls:
            print("Downloading", name, flush=True)
            r = subprocess.run(["curl.exe" if os.name == "nt" else "curl", "-fsSL", "--retry", "2",
                                "--connect-timeout", "15", "--max-time", "240",
                                "-H", "Accept: application/vnd.github.raw+json",
                                url, "-o", str(path.with_suffix(".part"))])
            if r.returncode == 0 and digest(path.with_suffix(".part")) == expected:
                path.with_suffix(".part").replace(path)
                break
        else:
            raise RuntimeError(f"Cannot verify {name}. See README for offline build.")


def norm(text):
    return SPACE.sub(" ", unicodedata.normalize("NFKC", text).lower().replace("’", "'").strip())


def clean(text):
    return SPACE.sub(" ", text.replace("\x00", " ")).strip()


def pages(name, rows):
    """Header, a fixed-width binary-search directory, independent zlib streams."""
    path = OUT / name
    ordered = sorted(rows)
    count = (len(ordered) + PAGE - 1) // PAGE
    with path.open("wb") as out:
        out.write(struct.pack(">4sII", b"CLX1", count, len(ordered)))
        out.seek(12 + 112 * count)
        directory = []
        for i in range(0, len(ordered), PAGE):
            keys = ordered[i:i+PAGE]
            data = "\n".join(k + "\t" + rows[k] for k in keys).encode()
            assert len(data) < 256 * 1024 and len(keys[0].encode()) <= 103
            payload = zlib.compress(data, 6)
            directory.append(struct.pack(">104sII", keys[0].encode(), out.tell(), len(payload)))
            out.write(payload)
        out.seek(12)
        out.writelines(directory)
    print(name, len(ordered), path.stat().st_size, flush=True)


def ipa(name):
    with (CACHE / name).open(encoding="utf-8") as src:
        return dict(line.rstrip("\n").split("\t", 1) for line in src if "\t" in line)


def terms():
    curated = {}
    for line in (ROOT / "lexicon/terms.txt").read_text("utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        fields = line.split("|")
        assert 3 <= len(fields) <= 7, line
        fields += [""] * (7 - len(fields))
        word, category, desc, uk, us, quote, translated = fields
        key = norm(word)
        assert key not in curated and category in ("学术", "生医", "技术", "通用"), line
        assert bool(quote) == bool(translated), line
        assert uk.strip() and us.strip(), f"Missing paired IPA for {word}"
        curated[key] = fields
    return curated


def main():
    fetch()
    OUT.mkdir(parents=True, exist_ok=True)
    uk, us = ipa("en_UK.txt"), ipa("en_US.txt")
    manual = terms()
    rows, words, reverse = {}, {}, defaultdict(list)
    stats = Counter()

    def add(key, word, meaning, rank, flex):
        word, category, desc, br, am, example, cn = manual.get(key, (word,) + ("",) * 6)
        if desc:
            rank = min(rank, 200)
        tag = category
        if not tag:
            if "[医]" in meaning:
                tag = "生医"
            elif "[计]" in meaning:
                tag = "技术"
        b = f"/{br}/" if br else uk.get(key, "")
        a = f"/{am}/" if am else us.get(key, "")
        stats[tag or "其他"] += 1
        stats["双音标"] += bool(b and a)
        stats["单音标及以上"] += bool(b or a)
        rows[key] = "\t".join([word, meaning, b, a, tag, desc, example, cn, flex, str(rank)])
        if SIMPLE.fullmatch(key) and (rank < 80000 or key in manual):
            words[key] = rank
        seen = set()
        for text, bonus in ((desc, -100000), (meaning.replace("\\n", "\n"), 0)):
            for i, part in enumerate(SPLIT.split(text)[:16]):
                term = LABEL.sub("", part.strip()).strip()
                if not 1 <= len(term) <= 16 or not HAN.search(term):
                    continue
                if any(c in term for c in "…（）()[]。!?：/="):
                    continue
                term = norm(term)
                if term in seen:
                    continue
                seen.add(term)
                reverse[term].append((bonus + rank + i * 200, key))

    with (CACHE / "ecdict.csv").open(encoding="utf-8-sig", newline="") as fp:
        for row in csv.DictReader(fp):
            word = clean(row["word"])
            key = norm(word)
            if not key or len(key.encode()) > 96 or not key.isascii() or not re.search("[a-z]", key):
                continue
            if key in rows or "|" in key:
                continue
            meaning = clean(row["translation"])[:850]
            if not meaning or not HAN.search(meaning):
                continue
            rank = min(int(row[x] or 0) or 999999 for x in ("bnc", "frq"))
            if row["tag"]:
                rank = min(rank, 49000)
            add(key, word, meaning, rank, clean(row["exchange"])[:220])
    for key in manual:
        if key not in rows:
            add(key, key, "", 80, "")
    assert len(rows) > 500000 and len(reverse) > 200000
    assert len(words) > 18000 and stats["双音标"] > 25000
    for k in ("hello", "algorithm", "protein", "apple"):
        assert all(rows[k].split("\t")[2:4])
    assert min(reverse["蛋白质"])[1] == "protein"
    assert min(reverse["算法"])[1] == "algorithm"
    pages("words.clx", rows)
    pages("han.clx", {k: "|".join(w for _, w in sorted(v)[:8]) for k, v in reverse.items()})
    # A sequential, frequency-ordered byte stream. No in-memory set or edit-distance index on device.
    with (OUT / "spell.clx").open("wb") as out:
        for k in sorted(words, key=lambda k: (words[k], k)):
            out.write(bytes([len(k)]) + k.encode())
    stats.update({"词条": len(rows), "中文索引": len(reverse), "纠错": len(words), "精选": len(manual)})
    (OUT / "topics.txt").write_text("\n".join(
        f"{v[1]}\t{k}\t{v[0]}\t{v[2]}" for k, v in manual.items() if v[1] != "通用"
    ), encoding="utf-8")
    (OUT / "stats.json").write_text(json.dumps(stats, ensure_ascii=False), encoding="utf-8")
    notices = "\n\n".join((ROOT / "lexicon" / n).read_text(encoding="utf-8")
                          for n in ["ECDICT.LICENSE", "IPA.LICENSE"])
    (OUT / "licenses.txt").write_text(notices, encoding="utf-8")
    print(json.dumps(stats, ensure_ascii=False))


if __name__ == "__main__":
    main()
