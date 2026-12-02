#!/usr/bin/env python3
"""Make D2 SVGs use the document fonts.

D2 embeds its fonts under generated family names. Typst renders SVG text
with its own fonts, so the families are mapped back to Inter / JetBrains Mono
and the embedded @font-face blocks are removed (smaller files, one font set).
"""
import re
import sys

for path in sys.argv[1:]:
    with open(path, encoding="utf-8") as fh:
        s = fh.read()
    s = re.sub(r"@font-face\s*\{[^}]*\}", "", s)
    s = re.sub(r'"d2-\d+-font-regular"', '"Inter"', s)
    s = re.sub(r'"d2-\d+-font-bold"', '"Inter"; font-weight: 600', s)
    s = re.sub(r'"d2-\d+-font-semibold"', '"Inter"; font-weight: 600', s)
    s = re.sub(r'"d2-\d+-font-italic"', '"Inter"; font-style: italic', s)
    s = re.sub(r'"d2-\d+-font-mono[-\w]*"', '"JetBrains Mono"', s)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(s)
