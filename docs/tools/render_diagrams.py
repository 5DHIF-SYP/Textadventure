#!/usr/bin/env python3
"""Render all D2 diagrams to SVG, once for the light and once for the dark colour scheme.

Sources: docs/diagrams/*.d2 and the generated docs/generated/*.d2.
Output:  docs/public/diagrams/<name>.light.svg and <name>.dark.svg (not versioned).
The shared theme comes from d2theme.py; the dark variant swaps its colours.
"""
import re
import json
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

DOCS = Path(__file__).resolve().parents[1]
OUT = DOCS / "public" / "diagrams"
FONTS = DOCS / "assets" / "fonts"

# light colour -> dark colour (palette of d2theme.py)
DARK = {
    "#1F2328": "#EEF1F4",  # ink
    "#57606A": "#B4BCC6",  # slate
    "#6E7781": "#A3ACB6",  # muted
    "#8C959F": "#98A1AB",
    "#D0D7DE": "#4A4F58",  # hairline
    "#E6EAEF": "#3A3E46",
    "#F6F8FA": "#2B2F36",  # surface
    "#FBFCFD": "#23262C",
    "#FFFFFF": "#262A30",  # paper (node fill)
    "#1A7F4B": "#7EE2A8",  # accent
    "#2DA160": "#4CC283",
    "#EAF6EF": "#1D3A2A",  # accent tint
    "#B58100": "#E3B341",  # warning
    "#FBF5E4": "#3A3020",
}


def to_dark(text: str) -> str:
    return re.sub(r"#[0-9A-Fa-f]{6}", lambda m: DARK.get(m.group(0).upper(), m.group(0)), text)


def theme(dark: bool) -> str:
    light = subprocess.run([sys.executable, str(DOCS / "tools" / "d2theme.py")],
                           check=True, capture_output=True, text=True).stdout
    return to_dark(light) if dark else light


# Globs in an imported file do not reach the importing diagram, so they are
# inserted into every source right after the theme import. An explicit class wins.
EDGE_GLOBS = "\n".join(f"(** {op} **)[*].class: edge" for op in ("->", "<-", "<->", "--")) + """
**: {
  &shape: sql_table
  style.font-size: 13
  style.stroke-width: 1
}
**: {
  &class: boundary
  label.near: top-left
}
**: {
  &shape: class
  style.font-size: 13
  style.stroke-width: 1
}"""


def with_edge_globs(text: str) -> str:
    return text.replace("...@_theme\n", "...@_theme\n" + EDGE_GLOBS + "\n", 1)


def set_size(svg: Path) -> None:
    """Natural width and height for <img>, and a transparent canvas."""
    text = svg.read_text(encoding="utf-8")
    m = re.search(r'<svg [^>]*?viewBox="0 0 ([\d.]+) ([\d.]+)"', text)
    if m and 'width=' not in text[:m.end()]:
        text = text.replace(m.group(0), f'{m.group(0)} width="{m.group(1)}" height="{m.group(2)}"', 1)
    # transparent canvas, so the diagram sits on the page background in every theme
    text = re.sub(r'(<rect x="-?[\d.]+" y="-?[\d.]+" [^>]*?rx="0" )fill="#[0-9A-Fa-f]{6}" class=" fill-N7"', r'\1fill="none"', text, count=1)
    svg.write_text(text, encoding="utf-8")


def main() -> None:
    sources = sorted((DOCS / "diagrams").glob("*.d2")) + sorted((DOCS / "generated").glob("*.d2"))
    shutil.rmtree(OUT, ignore_errors=True)
    OUT.mkdir(parents=True)
    for scheme in ("light", "dark"):
        with tempfile.TemporaryDirectory() as tmp:
            tmp = Path(tmp)
            (tmp / "_theme.d2").write_text(theme(scheme == "dark"), encoding="utf-8")
            name = json.loads((DOCS / "project.json").read_text(encoding="utf-8"))["name"]
            for src in sources:
                text = with_edge_globs(src.read_text(encoding="utf-8").replace("{{NAME}}", name))
                # colours written into a diagram follow the palette swap as well
                (tmp / src.name).write_text(to_dark(text) if scheme == "dark" else text, encoding="utf-8")
            for src in sources:
                target = OUT / f"{src.stem}.{scheme}.svg"
                result = subprocess.run(
                    ["d2", "--layout=elk", "--pad=12",
                     "--elk-nodeNodeBetweenLayers=36", "--elk-edgeNodeBetweenLayers=24",
                     f"--font-regular={FONTS / 'Inter-Regular.ttf'}",
                     f"--font-bold={FONTS / 'Inter-SemiBold.ttf'}",
                     f"--font-italic={FONTS / 'Inter-Italic.ttf'}",
                     str(tmp / src.name), str(target)],
                    capture_output=True, text=True)
                if result.returncode != 0:
                    sys.exit(f"{src.name}: {result.stderr.strip()}")
                set_size(target)
                target.chmod(0o644)
    print(f"rendered {len(sources)} diagrams to {OUT.relative_to(DOCS)}")


if __name__ == "__main__":
    main()
