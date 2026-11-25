#!/usr/bin/env bash
# Render every PDF page to PNG for visual review: docs/build/preview/page-NN.png
set -euo pipefail
DOCS="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PDF="$(ls -t "$DOCS"/build/*-dokumentation-v*.pdf | grep -v -- "-bernstein" | head -1)"
OUT="$DOCS/build/preview"
rm -rf "$OUT" && mkdir -p "$OUT"
pdftoppm -r "${DPI:-70}" -png "$PDF" "$OUT/page"
echo "✓ $(ls "$OUT" | wc -l | tr -d ' ') Seiten in $OUT"
