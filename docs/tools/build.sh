#!/usr/bin/env bash
# Build the PDF documentation in one step:
#   1. generate data from code and content
#   2. render all D2 diagrams to SVG (in the document fonts)
#   3. typeset the PDF with Typst
#
# Usage:  docs/tools/build.sh            (or: make docs)
#         PDF_STANDARD=ua-1              passed to typst --pdf-standard ("" to disable)
#         DOCS_VERSION=0.1.22            version shown in the PDF (default: from Git tags)
set -euo pipefail

DOCS="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROOT="$(cd "$DOCS/.." && pwd)"
BUILD="$DOCS/build"
FONTS="$DOCS/assets/fonts"
PDF_STANDARD="${PDF_STANDARD-ua-1}"

# The documentation carries the app version: the release tag on HEAD, otherwise the
# last release tag with "-dev" (a build between two releases).
TAG_PATTERN='v[0-9]*.[0-9]*.[0-9]*'
if [ -n "${DOCS_VERSION:-}" ]; then
  VERSION="${DOCS_VERSION#v}"
elif TAG="$(git -C "$ROOT" describe --tags --exact-match --match "$TAG_PATTERN" HEAD 2>/dev/null)"; then
  VERSION="${TAG#v}"
else
  LAST="$(git -C "$ROOT" describe --tags --abbrev=0 --match "$TAG_PATTERN" 2>/dev/null || echo v0.0.0)"
  VERSION="${LAST#v}-dev"
fi
COMMIT="$(git -C "$ROOT" rev-parse --short HEAD 2>/dev/null || echo unbekannt)"
if ! git -C "$ROOT" diff --quiet HEAD -- 2>/dev/null; then COMMIT="${COMMIT}+dirty"; fi
DATE="$(date +%F)"
SLUG="$(sed -n 's/^ *slug: *"\(.*\)",$/\1/p' "$DOCS/template/brand.typ")"
OUT="$BUILD/${SLUG}-dokumentation.pdf"

PY="$DOCS/tools/.venv/bin/python"
[ -x "$PY" ] || PY="python3"

echo "› Generatoren"
"$PY" "$DOCS/tools/generate.py"

echo "› Diagramme"
rm -rf "$BUILD/d2src" "$BUILD/diagrams"
mkdir -p "$BUILD/d2src" "$BUILD/diagrams"
cp "$DOCS"/diagrams/*.d2 "$DOCS"/generated/*.d2 "$BUILD/d2src/"
"$PY" "$DOCS/tools/d2theme.py" > "$BUILD/d2src/_theme.d2"

for src in "$BUILD"/d2src/*.d2; do
  name="$(basename "$src" .d2)"
  [ "$name" = "_theme" ] && continue
  d2 --layout=elk --pad=12 --elk-nodeNodeBetweenLayers=36 --elk-edgeNodeBetweenLayers=24 \
     --font-regular="$FONTS/Inter-Regular.ttf" \
     --font-bold="$FONTS/Inter-SemiBold.ttf" \
     --font-italic="$FONTS/Inter-Italic.ttf" \
     "$src" "$BUILD/diagrams/$name.svg" >/dev/null 2>"$BUILD/d2src/$name.log" \
     || { cat "$BUILD/d2src/$name.log"; exit 1; }
  "$PY" "$DOCS/tools/svgfonts.py" "$BUILD/diagrams/$name.svg"
done

echo "› PDF"
STD_ARGS=()
[ -n "$PDF_STANDARD" ] && STD_ARGS=(--pdf-standard "$PDF_STANDARD")
typst compile \
  --root "$ROOT" \
  --font-path "$FONTS" --ignore-system-fonts \
  --input version="$VERSION" --input commit="$COMMIT" --input date="$DATE" \
  ${STD_ARGS[@]+"${STD_ARGS[@]}"} \
  "$DOCS/main.typ" "$OUT"

echo "✓ $OUT ($(du -h "$OUT" | cut -f1))"

