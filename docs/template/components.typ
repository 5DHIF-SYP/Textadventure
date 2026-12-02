// Reusable building blocks: boxes, transcripts, code listings,
// chapter intros, key figures, diagrams.
#import "brand.typ": *

// ---------------------------------------------------------------- utilities
#let label-text(body, color: slate) = text(
  font: font-sans, size: 7.5pt, weight: 600, tracking: 0.08em, fill: color,
  upper(body),
)

#let mono(body) = text(font: font-mono, size: 0.92em, body)

// ---------------------------------------------------------------- info boxes
// kind: "note" | "tip" | "warning" | "danger" | "decision"
#let callout(kind: "note", title: none, body) = {
  let s = status.at(kind)
  block(
    width: 100%,
    breakable: false,
    above: g(2), below: g(2),
    fill: s.tint,
    radius: (right: 3pt),
    stroke: (left: 3pt + s.bar),
    inset: (left: g(2), right: g(2), top: g(1.5), bottom: g(1.5)),
  )[
    #set par(spacing: 0.8em)
    #text(weight: 700, fill: s.bar, size: 9pt)[#s.label]#if title != none [ #h(4pt) #text(weight: 600, fill: ink, size: 9pt, title)]
    #v(-2pt)
    #set text(size: 9.6pt)
    #body
  ]
}
#let note(title: none, body)     = callout(kind: "note", title: title, body)
#let tip(title: none, body)      = callout(kind: "tip", title: title, body)
#let warning(title: none, body)  = callout(kind: "warning", title: title, body)
#let danger(title: none, body)   = callout(kind: "danger", title: title, body)
#let decision(adr: none, title: none, body) = callout(
  kind: "decision",
  title: title,
  [#body#if adr != none [ #h(2pt) #text(fill: slate, size: 8.5pt)[→ siehe #adr]]],
)

// ---------------------------------------------------------------- implementation status
// Glyphs drawn in Typst: filled = done, half = partial, ring = planned.
#let status-names = (done: "umgesetzt", partial: "teilweise", planned: "geplant")

#let status-glyph(s, size: 6.5pt) = {
  let r = size / 2
  box(width: size, height: size, baseline: 0.5pt, {
    if s == "done" {
      circle(radius: r, fill: accent-fill, stroke: 0.8pt + accent-fill)
    } else if s == "partial" {
      place(circle(radius: r, fill: none, stroke: 0.8pt + accent-fill))
      place(box(width: r, height: size, clip: true, circle(radius: r, fill: accent-fill, stroke: 0.8pt + accent-fill)))
    } else {
      circle(radius: r, fill: none, stroke: 0.8pt + slate)
    }
  })
}

#let status-label(s) = [#status-glyph(s) #h(3pt) #status-names.at(s)]

// The status row is only shown in the technical documentation (see main.typ).
#let status-rows = state("status-rows", false)

// Areas from docs/status.yaml whose `chapters` list contains this chapter.
#let chapter-status-row() = context {
  if not status-rows.get() { return }
  let hs = query(heading.where(level: 1).before(here()))
  if hs.len() == 0 { return }
  let h = hs.last()
  if type(h.numbering) != function { return }
  let no = counter(heading).at(h.location()).first() - 1
  let areas = json("/docs/generated/status.json").filter(a => no in a.at("chapters", default: ()))
  if areas.len() == 0 { return }
  let target = query(<app-status>)
  v(g(1.25))
  line(length: 100%, stroke: 0.5pt + hairline)
  v(g(1))
  grid(
    columns: (1fr, auto), align: horizon,
    label-text[Umsetzungsstand],
    if target.len() > 0 {
      let loc = target.first().location()
      link(loc, text(size: 8pt, fill: slate)[Details: Anhang #numbering(target.first().numbering, ..counter(heading).at(loc)), S.~#counter(page).at(loc).first()])
    },
  )
  v(4pt)
  set text(size: 9.6pt)
  grid(
    columns: (1fr, 1fr), column-gutter: g(3), row-gutter: 6pt,
    ..areas.map(a => grid(
      columns: (12pt, 1fr), align: horizon,
      status-glyph(a.status),
      [#a.label #text(fill: slate, size: 8.5pt)[· #status-names.at(a.status)]],
    ))
  )
}

// ---------------------------------------------------------------- chapter intro
// Rendered directly below the level-1 heading.
#let intro(audience: (), lead: [], topics: ()) = {
  block(above: g(1), below: g(1))[
    #set par(leading: 0.62em)
    #text(size: 12.5pt, fill: ink, weight: 400, lead)
  ]
  if audience.len() > 0 {
    block(below: g(3))[
      #label-text[Primär für] #h(6pt)
      #for (i, a) in audience.enumerate() {
        box(
          inset: (x: 6pt, y: 3pt), radius: 10pt,
          stroke: 0.6pt + hairline,
          text(size: 8pt, fill: ink, weight: 500, a),
        )
        if i < audience.len() - 1 { h(4pt) }
      }
    ]
  }
  if topics.len() > 0 {
    block(
      width: 100%, below: g(4),
      inset: (top: g(1.5), bottom: g(1.5)),
      stroke: (top: 0.5pt + hairline, bottom: 0.5pt + hairline),
    )[
      #label-text[In diesem Kapitel]
      #v(4pt)
      #set text(size: 9.6pt)
      #grid(
        columns: (1fr, 1fr), column-gutter: g(3), row-gutter: 6pt,
        ..topics.map(t => grid(
          columns: (10pt, 1fr),
          text(fill: accent, weight: 700)[›], t,
        ))
      )
      #chapter-status-row()
    ]
  }
}

// ---------------------------------------------------------------- summary
#let summary(..items) = block(
  width: 100%, breakable: false,
  above: g(3), below: g(2),
  fill: accent-tint,
  radius: 4pt,
  inset: g(2.5),
)[
  #label-text(color: accent)[Das Wichtigste in Kürze]
  #v(6pt)
  #set text(size: 9.8pt)
  #set par(spacing: 0.7em)
  #for it in items.pos() {
    grid(
      columns: (14pt, 1fr),
      text(fill: accent, weight: 700, font: font-mono)[✓], it,
    )
  }
]

// ---------------------------------------------------------------- transcript
// lines: array of strings. Lines starting with ">" are player input.
#let transcript(title: "Beispielsitzung", caption: none, lines) = {
  let body = block(
    width: 100%, breakable: false,
    fill: term-bg, radius: 5pt,
    inset: (x: g(2.5), top: g(1.5), bottom: g(2)),
  )[
    #set par(leading: 0.55em, spacing: 0.55em, justify: false)
    #set text(font: font-mono, size: 8.8pt, fill: term-fg, hyphenate: false)
    #grid(
      columns: (1fr, auto),
      text(fill: term-dim, size: 7.5pt, tracking: 0.08em, upper(title)),
      text(fill: accent-on-dark, size: 7.5pt)[>\_],
    )
    #v(2pt)
    #for (i, l) in lines.enumerate() {
      if l.starts-with(">") {
        block(above: if i == 0 { 0.7em } else { 1.25em }, below: 0.62em)[
          #text(fill: accent-on-dark, weight: 700)[>]#text(fill: accent-on-dark, l.slice(1))
        ]
      } else if l.starts-with("#") {
        // stage direction / narration marker, rendered dimmed
        block(above: 0.62em, below: 0.62em, text(fill: term-dim, style: "italic", l.slice(1).trim()))
      } else if l == "" {
        v(0.4em)
      } else {
        block(above: 0.62em, below: 0.62em, l)
      }
    }
  ]
  if caption != none {
    figure(body, kind: "transcript", supplement: [Transkript], caption: caption)
  } else { body }
}

// ---------------------------------------------------------------- code listing
// Include lines [from, to] (1-based, inclusive) of a repository file.
// `path` is relative to the repository root (compile with --root ..).
#let source-lines(path, from: none, to: none, before: 0, after: 0) = {
  let all = read("/" + path).replace("\r\n", "\n").split("\n").map(l => l.replace(
    regex("(:\s*)['\"]?TODO[^'\"]*['\"]?\s*$"), m => m.captures.at(0) + "…"))
  if all.len() > 0 and all.last() == "" { all = all.slice(0, -1) }
  // `from`/`to` are line numbers or search texts. A text selects the first
  // line containing it (for `to`: the first such line at or after `from`),
  // so excerpts follow the source when lines are added above them.
  let find(needle, start) = {
    let hit = all.slice(start - 1).position(l => l.contains(needle))
    assert(hit != none, message: path + ": text not found: " + needle)
    start + hit
  }
  let a = if from == none { 1 } else if type(from) == str { find(from, 1) } else { from }
  let b = if to == none { all.len() } else if type(to) == str { find(to, a) } else { calc.min(to, all.len()) }
  a = calc.max(1, a - before)
  b = calc.min(all.len(), b + after)
  (text: all.slice(a - 1, b).join("\n"), from: a, to: b, total: all.len())
}

#let listing(path, from: none, to: none, before: 0, after: 0, lang: none, caption: none, numbers: true, omit: ()) = {
  let src = source-lines(path, from: from, to: to, before: before, after: after)
  let ext = path.split(".").last()
  let language = if lang != none { lang } else if ext == "yml" { "yaml" } else if path.ends-with("Dockerfile") { "dockerfile" } else { ext }
  let range = if src.from == 1 and src.to == src.total { "" } else { ":" + str(src.from) + "–" + str(src.to) }
  let header = block(
    width: 100%, fill: rgb("#EEF1F4"),
    inset: (x: g(1.5), y: 6pt),
    radius: (top: 4pt),
    stroke: (bottom: 0.5pt + hairline),
  )[
    #set text(font: font-mono, size: 7.8pt, fill: slate)
    #grid(columns: (1fr, auto),
      [#text(fill: ink, weight: 500, path)#text(fill: muted, range)],
      text(fill: muted, upper(language)),
    )
  ]
  let code = block(
    width: 100%, fill: surface,
    inset: (x: g(1.5), y: g(1.25)),
    radius: (bottom: 4pt),
  )[
    #set par(justify: false, leading: 0.5em)
    #show grid: set block(above: 0.5em, below: 0em)
    #show raw.line: it => {
      if numbers {
        // wrapped continuation lines stay aligned with the code
        grid(
          columns: (2.2em, 1.1em, 1fr),
          align(right, text(fill: rgb("#A0A7B0"), str(it.number + src.from - 1))),
          [],
          it.body,
        )
      } else { it.body }
    }
    #set text(font: font-mono, size: size-code)
    #raw(src.text, lang: language, block: true)
  ]
  // short listings never split; long ones may break between lines
  let body = block(
    width: 100%, breakable: src.to - src.from > 30, stroke: 0.5pt + hairline, radius: 4pt, clip: true,
    stack(header, code),
  )
  if caption != none {
    figure(body, kind: raw, supplement: [Listing], caption: caption)
  } else { body }
}

// Inline code block that is not taken from a file (e.g. shell commands).
#let shell(caption: none, body) = {
  let b = block(
    width: 100%, fill: surface, radius: 4pt, stroke: 0.5pt + hairline,
    inset: (x: g(1.5), y: g(1.25)),
  )[
    #set text(font: font-mono, size: size-code)
    #set par(justify: false)
    #body
  ]
  if caption != none { figure(b, kind: raw, supplement: [Listing], caption: caption) } else { b }
}

// ---------------------------------------------------------------- diagrams
// Diagrams are rendered by D2 into build/diagrams/<name>.svg.
#let diagram(name, caption: none, alt: none, width: auto, scale: 0.66, placement: auto, max-height: 125mm) = {
  let path = "/docs/build/diagrams/" + name + ".svg"
  let body = layout(size => {
    let dims = measure(image(path))
    let nat = dims.width * scale
    // cap the height (default 125 mm) so tall diagrams do not fill a whole page
    let max-h = max-height
    let by-h = max-h * (dims.width / dims.height)
    let wanted = if width == auto { calc.min(nat, size.width) }
      else if type(width) == ratio { width * size.width }
      else if type(width) == relative { width.ratio * size.width + width.length }
      else { width }
    let w = calc.min(wanted, by-h)
    align(center, image(path, width: w, alt: alt))
  })
  figure(body, kind: image, supplement: [Abb.], caption: caption, placement: placement)
}

// ---------------------------------------------------------------- key figures
#let kpi(value, label, sub: none, size: 20pt) = block(
  width: 100%, inset: (x: g(1.5), y: g(1.25)),
  stroke: (left: 2pt + accent-fill), fill: surface, radius: (right: 3pt),
)[
  #box(text(font: font-display, size: size, weight: 700, fill: ink, tracking: -0.01em, value))
  #v(-6pt)
  #text(size: 8pt, fill: slate, weight: 500, label)
  #if sub != none { linebreak(); text(size: 7.5pt, fill: muted, sub) }
]

#let kpi-row(..items) = grid(
  columns: (1fr,) * items.pos().len(), column-gutter: g(1.5),
  ..items.pos(),
)

// ---------------------------------------------------------------- tags/pills
#let pill(body, color: slate) = box(
  inset: (x: 5pt, y: 2pt), radius: 8pt, stroke: 0.6pt + color,
  text(size: 7.5pt, weight: 600, fill: color, body),
)

// A requirement ID; links to its entry in the appendix list when it is there.
#let req(id) = context {
  let body = text(font: font-mono, size: 0.85em, fill: slate, id)
  let target = query(label("req-" + id))
  if target.len() > 0 { link(target.first().location(), body) } else { body }
}

// Intermediate heading below level 3 (not numbered, not in the outline).
// A styled paragraph keeps the PDF/UA heading hierarchy consecutive.
#let subhead(body) = block(above: 12pt, below: 6pt, sticky: true,
  text(font: font-sans, size: 10.5pt, weight: 700, fill: ink, body))
