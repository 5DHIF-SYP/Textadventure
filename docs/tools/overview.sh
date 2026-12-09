#!/usr/bin/env bash
# Build the project overview (Projektvorstellung) into docs/projektvorstellung/.
# Manual only: neither `make docs` nor the CI workflow builds it. The PDF is
# committed because the document is maintained by hand.
# Usage: docs/tools/overview.sh   (or: make overview)
set -euo pipefail
DOCS="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROOT="$(cd "$DOCS/.." && pwd)"
FONTS="$DOCS/assets/fonts"

# Diagrams and generated data come from the documentation build.
"$DOCS/tools/build.sh" >/dev/null

# The overview is maintained by hand and keeps its own version.
VERSION="1.0.0"
COMMIT="$(git -C "$ROOT" rev-parse --short HEAD 2>/dev/null || echo unbekannt)"
if ! git -C "$ROOT" diff --quiet HEAD -- 2>/dev/null; then COMMIT="${COMMIT}+dirty"; fi
OUT="$DOCS/projektvorstellung/answer-key-projektvorstellung-v${VERSION}.pdf"

typst compile --root "$ROOT" --font-path "$FONTS" --ignore-system-fonts \
  --input version="$VERSION" --input commit="$COMMIT" --input date="$(date +%F)" \
  --pdf-standard ua-1 "$DOCS/projektvorstellung/projektvorstellung.typ" "$OUT"
echo "✓ $OUT ($(du -h "$OUT" | cut -f1))"
