#!/usr/bin/env python3
"""Spell-check the rendered PDF text with LanguageTool (de-AT).

The text is extracted from the PDF with PyMuPDF, so the check sees what
readers see. Monospace text (code, keys, game transcripts) and English lines
are skipped; words the en-US speller accepts are ignored as well.
Project terms live in docs/tools/wordlist.txt.

Usage: spellcheck.py <pdf>   (env LT_URL, default http://localhost:8081)
Exit code 1 if findings remain.
"""
import json
import os
import re
import subprocess
import sys
import urllib.parse
import urllib.request
from pathlib import Path

LT_URL = os.environ.get("LT_URL", "http://localhost:8081").rstrip("/")
HERE = Path(__file__).resolve().parent
WORDS = {w.strip() for w in (HERE / "wordlist.txt").read_text(encoding="utf-8").splitlines()
         if w.strip() and not w.startswith("#")}
EN = {"the", "you", "is", "to", "a", "of", "and", "in", "it", "there", "has", "at", "on", "can", "are", "with", "for", "an", "be", "not", "your", "this"}
# Rules that only produce noise on text extracted from a typeset PDF
DISABLED = ",".join([
    "WHITESPACE_RULE", "DE_CASE", "COMMA_PARENTHESIS_WHITESPACE", "UNPAIRED_BRACKETS",
    "DOPPELTES_AUSRUFEZEICHEN", "PUNKTUATION_DATUM", "LEERZEICHEN_HINTER_DOPPELPUNKT",
    "TYPOGRAFISCHE_ANFUEHRUNGSZEICHEN", "BISSTRICH", "DE_DOUBLE_PUNCTUATION",
    "EINHEITEN_METRISCH", "FALSCHE_VERWENDUNG_DES_BINDESTRICHS", "GERMAN_WORD_REPEAT_BEGINNING_RULE",
    "DE_SENTENCE_WHITESPACE", "ABKUERZUNG_LEERZEICHEN", "ZUSAMMENGESETZTE_VERBEN",
    "UPPERCASE_SENTENCE_START", "KOMMA_ZWISCHEN_HAUPT_UND_NEBENSATZ", "EMPFOHLENE_ZUSAMMENSCHREIBUNG",
])


def english(line: str) -> bool:
    toks = re.findall(r"[A-Za-z']+", line.lower())
    return len(toks) >= 3 and sum(t in EN for t in toks) / len(toks) > 0.18


def codeish(line: str) -> bool:
    return bool(re.search(r"[{}=;]|::|->|^\s*[-#>│├└]|\w+\.\w{2,4}\b|`", line))


def text_from_pdf(pdf: str) -> list[tuple[int, str]]:
    """Prose text per page: monospace spans (code, keys, transcripts) are skipped."""
    import fitz  # PyMuPDF

    chunks = []
    with fitz.open(pdf) as doc:
        for no, page in enumerate(doc, 1):
            lines = []
            for b in page.get_text("dict")["blocks"]:
                for line in b.get("lines", []):
                    t = "".join(sp["text"] if "Mono" not in sp["font"] else " " for sp in line["spans"]).strip()
                    if t and not english(t):
                        lines.append(t)
            # Re-join words hyphenated at a line end. In multi-column layouts the
            # continuation can follow a few lines later, so fragments wait in a queue.
            out, pending = [], []
            for t in lines:
                if pending and t[:1].islower():
                    frag = pending.pop(0)
                    m = re.search(r"(\S+)$", frag)
                    t = m.group(1) + t
                    frag = frag[: m.start()].rstrip()
                    if frag:
                        out.append(frag)
                if re.search("[a-zäöüß][\u00ad\u2010-]$", t) and not re.search("[A-ZÄÖÜ][a-zäöüß]*-$", t.split()[-1]):
                    pending.append(t[:-1])
                    continue
                out.append(t)
            out += pending
            text = "\n".join(out)
            text = re.sub("[\U0001D400-\U0001D7FF]", "", text)
            # The requirement list is quoted verbatim in English from the source document.
            if "ID\nAnforderung\nPrio." in text or "Anforderungsübersicht" in text:
                continue
            if text:
                chunks.append((no, text))
    return chunks


def check(text: str, lang: str = "de-AT") -> list[dict]:
    data = urllib.parse.urlencode({
        "text": text, "language": lang,
        # The CI gate checks spelling; text extracted from a typeset PDF
        # breaks sentences at captions and table cells, so grammar rules
        # would mostly report layout artefacts.
        "enabledOnly": "true", "enabledCategories": "TYPOS",
    }).encode()
    with urllib.request.urlopen(f"{LT_URL}/v2/check", data=data, timeout=120) as resp:
        return json.load(resp)["matches"]


def ignored(word: str) -> bool:
    w = word.strip(".,;:()[]„“\"'")
    if not w or w in WORDS or w.lower() in {x.lower() for x in WORDS}:
        return True
    if " " in w and all(p in WORDS for p in w.split()):
        return True
    if re.search(r"[\d_/.@]|[a-z][A-Z]|^[A-Z0-9-]{2,}$", w):  # ids, paths, camelCase, acronyms
        return True
    return False


def english_words(words: set[str]) -> set[str]:
    """Words that the en-US speller accepts (requirement texts, game terms)."""
    if not words:
        return set()
    ordered = sorted(words)
    text = "\n".join(ordered)
    bad = set()
    for m in check(text, "en-US"):
        if m["rule"]["issueType"] == "misspelling":
            bad.add(text[m["offset"]: m["offset"] + m["length"]])
    return set(ordered) - bad


def main() -> int:
    pdf = sys.argv[1]
    hits = []
    for page, text in text_from_pdf(pdf):
        for m in check(text):
            word = text[m["offset"]: m["offset"] + m["length"]]
            if not ignored(word):
                hits.append((page, m, word))
    spelled = {w for _, m, w in hits if m["rule"]["issueType"] == "misspelling" and " " not in w}
    en = english_words(spelled)
    findings = 0
    for page, m, word in hits:
        if word in en:
            continue
        ctx = m["context"]["text"].replace("\n", " ")
        sugg = ", ".join(r["value"] for r in m.get("replacements", [])[:3])
        print(f"S. {page:>2}  [{m['rule']['id']}]  „{word}“ → {sugg or '–'}\n        … {ctx} …")
        findings += 1
    print(f"{findings} Befund(e)")
    return 1 if findings else 0


if __name__ == "__main__":
    sys.exit(main())
