# Brand – Answer Key

Compact visual identity for the documentation. All values are defined as tokens in `brand.typ`; diagrams use the same colours via `tools/d2theme.py`.

## Name and signet

- Name: **Answer Key** (game title), subtitle "Technische Dokumentation".
- Signet: stylised prompt `>_` in the accent colour on the terminal background, rounded square.

## Colours

| Role | Value | Use |
|---|---|---|
| Ink | `#1F2328` | body text, headings |
| Slate | `#57606A` | header/footer, table heads, captions |
| Hairline | `#D0D7DE` | rules, table lines |
| Surface | `#F6F8FA` | code blocks, info boxes |
| Terminal | `#0D1117` / `#E6EDF3` | game transcripts only |
| Accent – Phosphor (default) | `#1A7F4B` text, `#2DA160` fill | chapter numbers, links, highlights |
| Accent – Amber (alternative) | `#9A5B0C` text, `#C77D1A` fill | same roles |

Phosphor green is derived from the game frontend (`Frontend/src/index.css`, `#C8F7C5` on `#0D0F0D`), darkened for print so text keeps a contrast of at least 4.5:1 on white. Switch variants with `make docs-amber` or `ACCENT=amber docs/tools/build.sh`.

Status colours (muted): note `#2F8F5B`, tip `#3B6EA8`, warning `#B58100`, danger `#B4373C`. Every box also carries a text label, so colour never carries meaning alone.

## Typography

- Text: **Inter** 10.5 pt, headings **Inter Display** (H1 24 pt, H2 16 pt, H3 12.5 pt).
- Code, commands, transcripts: **JetBrains Mono** ~8.8 pt.
- Both fonts are SIL OFL and embedded from `docs/assets/fonts/`.

## Layout

A4 portrait, single-sided, 22 mm margins, 8 pt spacing grid. No shadows, gradients or clip-art; whitespace instead of rules. Terminal styling is reserved for game transcripts and the cover.
