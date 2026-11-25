#!/usr/bin/env bash
# Quality gate for the built PDF:
#   1. every figure/table/listing label is referenced in the text
#   2. spelling (LanguageTool, de-AT) – needs a LanguageTool server at $LT_URL
#   3. external links (lychee)
#   4. fonts embedded, tagged PDF, file size < 10 MB
set -euo pipefail
DOCS="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PDF="$(ls -t "$DOCS"/build/*-dokumentation-v*.pdf | grep -v -- "-bernstein" | head -1)"
PY="$DOCS/tools/.venv/bin/python"; [ -x "$PY" ] || PY="python3"
export LT_URL="${LT_URL:-http://localhost:8081}"
fail=0

echo "› Verweise auf Abbildungen, Tabellen und Listings"
"$PY" - "$DOCS" <<'PYEOF' || fail=1
import glob, re, sys
src = "".join(open(f, encoding="utf-8").read() for f in glob.glob(sys.argv[1] + "/chapters/*.typ"))
labels = set(re.findall(r"<((?:fig|tab|lst|tr)-[\w-]+)>", src))
refs = set(re.findall(r"@((?:fig|tab|lst|tr)-[\w-]+)", src))
missing = sorted(labels - refs)
for m in missing: print("  nicht referenziert:", m)
print(f"  {len(labels)} Elemente, {len(missing)} ohne Verweis")
sys.exit(1 if missing else 0)
PYEOF

echo "› Rechtschreibung (LanguageTool $LT_URL)"
if curl -sf "$LT_URL/v2/languages" >/dev/null; then
  "$PY" "$DOCS/tools/spellcheck.py" "$PDF" || fail=1
else
  echo "  LanguageTool nicht erreichbar – lokal starten: languagetool-server --port 8081"; fail=1
fi

echo "› Links (lychee)"
# github.com links of a private repository need a token (CI: GITHUB_TOKEN)
if [ -z "${GITHUB_TOKEN:-}" ] && command -v gh >/dev/null; then export GITHUB_TOKEN="$(gh auth token 2>/dev/null || true)"; fi
URLS="$DOCS/build/links.txt"
pdfinfo -url "$PDF" | awk 'NR>1 {print $3}' | sort -u > "$URLS"
if [ "${SKIP_LINKS:-0}" = "1" ]; then
  echo "  übersprungen ($(wc -l < "$URLS" | tr -d ' ') URLs in $URLS, Prüfung im CI-Schritt)"
else
  lychee --no-progress --max-retries 2 "$URLS" || fail=1
fi

echo "› PDF-Technik"
pdffonts "$PDF" | awk 'NR>2 && $(NF-4)!="yes" {print "  nicht eingebettet: "$1; bad=1} END {exit bad}' || fail=1
pdfinfo "$PDF" | grep -q "Tagged: *yes" || { echo "  PDF ist nicht getaggt"; fail=1; }
size=$(wc -c < "$PDF")
[ "$size" -lt 10485760 ] || { echo "  Datei größer als 10 MB"; fail=1; }
echo "  $(pdfinfo "$PDF" | awk '/^Pages/ {print $2}') Seiten, $((size / 1024)) KB, Schriften eingebettet, getaggt"

[ "$fail" -eq 0 ] && echo "✓ Alle Prüfungen bestanden" || { echo "✗ Prüfungen fehlgeschlagen"; exit 1; }
