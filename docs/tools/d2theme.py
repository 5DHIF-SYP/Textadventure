#!/usr/bin/env python3
"""Print the shared D2 theme (classes) for the given accent variant.

Colours mirror docs/template/brand.typ so diagrams and text match.
Usage: d2theme.py phosphor|amber > _theme.d2
"""
import sys

ACCENTS = {
    "phosphor": {"accent": "#1A7F4B", "fill": "#2DA160", "tint": "#EAF6EF"},
    "amber": {"accent": "#9A5B0C", "fill": "#C77D1A", "tint": "#FBF3E6"},
}
a = ACCENTS.get(sys.argv[1] if len(sys.argv) > 1 else "phosphor", ACCENTS["phosphor"])

INK, SLATE, MUTED, LINE, SURFACE = "#1F2328", "#57606A", "#8C959F", "#D0D7DE", "#F6F8FA"
WARN, WARN_TINT = "#B58100", "#FBF5E4"

def cls(name, **style):
    shape = style.pop("shape", None)
    lines = [f"  {name}: {{"]
    if shape:
        lines.append(f"    shape: {shape}")
    if "width" in style:
        lines.append(f"    width: {style.pop('width')}")
    if "height" in style:
        lines.append(f"    height: {style.pop('height')}")
    if "label" in style:
        lines.append(f"    label: {style.pop('label')}")
    lines.append("    style: {")
    for k, v in style.items():
        k = k.replace("_", "-")
        if k == "stroke-width":
            v = max(1, round(float(v)))
        if isinstance(v, str) and not v.replace(".", "").isdigit() and v not in ("true", "false"):
            v = f'"{v}"'
        lines.append(f"      {k}: {v}")
    lines.append("    }")
    lines.append("  }")
    return "\n".join(lines)

base = dict(font_color=INK, font_size=13, stroke_width=1, border_radius=6)

classes = [
    cls("node", fill="#FFFFFF", stroke=MUTED, **base),
    cls("focus", fill=a["tint"], stroke=a["accent"], stroke_width=2, font_color=INK, font_size=14, border_radius=8, bold="true"),
    cls("core", fill=a["tint"], stroke=a["accent"], stroke_width=2, font_color=INK, font_size=13, border_radius=6),
    cls("component", fill="#FFFFFF", stroke=MUTED, **base),
    cls("container", fill="#FFFFFF", stroke=SLATE, stroke_width=1.5, font_color=INK, font_size=13, border_radius=6),
    cls("external", fill=SURFACE, stroke=MUTED, stroke_dash=4, font_color=SLATE, font_size=13, stroke_width=1, border_radius=6),
    cls("actor", fill=SURFACE, stroke=SLATE, stroke_width=1.5, border_radius=20, font_color=INK, font_size=12),
    cls("person", shape="person", fill=SURFACE, stroke=SLATE, font_color=INK, font_size=12, stroke_width=1),
    cls("store", shape="cylinder", fill=SURFACE, stroke=SLATE, font_color=INK, font_size=13, stroke_width=1.5),
    cls("volume", shape="stored_data", fill=SURFACE, stroke=MUTED, font_color=SLATE, font_size=12, stroke_width=1),
    cls("note", shape="page", fill="#FFFFFF", stroke=MUTED, font_color=SLATE, font_size=12, stroke_width=1),
    cls("boundary", fill="#FBFCFD", stroke=LINE, stroke_width=1.5, stroke_dash=3, font_color=SLATE, font_size=13, border_radius=10, bold="true"),
    cls("lane", fill="#FBFCFD", stroke=LINE, stroke_width=1, font_color=SLATE, font_size=13, border_radius=10, bold="true"),
    cls("trigger", shape="oval", fill="#FFFFFF", stroke=SLATE, font_color=INK, font_size=12, stroke_width=1.5),
    cls("job", fill="#FFFFFF", stroke=MUTED, font_color=INK, font_size=12, stroke_width=1, border_radius=6),
    cls("artifact", fill=a["tint"], stroke=a["accent"], font_color=INK, font_size=12, stroke_width=1.5, border_radius=6),
    cls("optional", stroke=MUTED, stroke_dash=4, font_color=SLATE, font_size=11),
    cls("seq", fill="#FFFFFF", stroke="#FFFFFF", font_color=INK, font_size=12),
    # state machines
    cls("initial", shape="circle", width=16, height=16, label='""', fill=INK, stroke=INK),
    cls("final", shape="circle", width=18, height=18, label='""', fill=INK, stroke=SLATE, stroke_width=4, double_border="true"),
    cls("state", fill="#FFFFFF", stroke=SLATE, font_color=INK, font_size=12, stroke_width=1.2, border_radius=14),
    cls("state-accent", fill=a["tint"], stroke=a["accent"], font_color=INK, font_size=12, stroke_width=1.6, border_radius=14),
    cls("state-warn", fill=WARN_TINT, stroke=WARN, font_color=INK, font_size=12, stroke_width=1.4, border_radius=14),
    # world and puzzles
    cls("room", fill="#FBFCFD", stroke=SLATE, stroke_width=1.5, font_color=INK, font_size=13, border_radius=10, bold="true"),
    cls("tile", fill="#FFFFFF", stroke=MUTED, font_color=INK, font_size=11, stroke_width=1, border_radius=3),
    cls("tile-start", fill=a["tint"], stroke=a["accent"], font_color=INK, font_size=11, stroke_width=2, border_radius=3),
    cls("passage", stroke=SLATE, font_color=SLATE, font_size=11),
    cls("door", stroke=WARN, stroke_dash=3, font_color=WARN, font_size=11),
    cls("place", fill="#FFFFFF", stroke=MUTED, font_color=INK, font_size=12, stroke_width=1, border_radius=8),
    cls("place-locked", fill=WARN_TINT, stroke=WARN, font_color=INK, font_size=12, stroke_width=1.5, border_radius=8),
    cls("step", fill="#FFFFFF", stroke=MUTED, font_color=INK, font_size=12, stroke_width=1, border_radius=6),
    cls("knowledge", shape="hexagon", fill=SURFACE, stroke=SLATE, font_color=INK, font_size=12, stroke_width=1),
    cls("item", shape="parallelogram", fill="#FFFFFF", stroke=SLATE, font_color=INK, font_size=12, stroke_width=1.2),
    cls("milestone", fill=a["tint"], stroke=a["accent"], font_color=INK, font_size=12, stroke_width=1.8, border_radius=6, bold="true"),
    cls("blocker", fill=WARN_TINT, stroke=WARN, font_color=INK, font_size=12, stroke_width=1.5, border_radius=6),
]

print("# generated by docs/tools/d2theme.py – do not edit")
print(f"""vars: {{
  d2-config: {{
    theme-overrides: {{
      N1: "{INK}"
      N2: "{SLATE}"
      N3: "{MUTED}"
      N4: "{LINE}"
      N5: "#E6EAEF"
      N6: "{SURFACE}"
      N7: "#FFFFFF"
      B1: "{INK}"
      B2: "{SLATE}"
      B3: "{LINE}"
      B4: "{SURFACE}"
      B5: "{SURFACE}"
      B6: "#FBFCFD"
      AA2: "{a['accent']}"
      AA4: "{a['tint']}"
      AA5: "#FBFCFD"
      AB4: "{a['tint']}"
      AB5: "#FBFCFD"
    }}
  }}
}}""")
print("classes: {")
print("\n".join(classes))
print("}")
# default look for all edges and unclassed shapes
print(f"""
(** -> **)[*].style.stroke: "{SLATE}"
(** -> **)[*].style.font-color: "{SLATE}"
(** -> **)[*].style.font-size: 11
(** -> **)[*].style.stroke-width: 1.2
""")
