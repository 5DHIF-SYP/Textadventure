// Renders the Markdown ADRs in docs/adr/ with a small, deliberately
// limited parser: "# Title", "- **Key:** value" metadata lines,
// "## Section", paragraphs, "- " bullets and `code`.
#import "brand.typ": *
#import "components.typ": label-text, pill

#let inline-md(s) = {
  // `code` and **bold** only
  let parts = s.split("`")
  for (i, p) in parts.enumerate() {
    if calc.odd(i) { raw(p) } else {
      let b = p.split("**")
      for (j, q) in b.enumerate() { if calc.odd(j) { strong(q) } else { q } }
    }
  }
}

#let parse-adr(src) = {
  let title = ""
  let meta = (:)
  let sections = ()
  let current = none
  for line in src.split("\n") {
    let l = line.trim(at: end)
    if l.starts-with("# ") { title = l.slice(2) }
    else if l.starts-with("## ") {
      if current != none { sections.push(current) }
      current = (heading: l.slice(3), blocks: ())
    } else if current == none {
      let m = l.match(regex("^- \*\*(.+?):\*\*\s*(.*)$"))
      if m != none { meta.insert(m.captures.at(0), m.captures.at(1)) }
    } else if l.starts-with("- ") {
      current.blocks.push((kind: "item", text: l.slice(2)))
    } else if l == "" {
      current.blocks.push((kind: "break", text: ""))
    } else {
      current.blocks.push((kind: "text", text: l))
    }
  }
  if current != none { sections.push(current) }
  (title: title, meta: meta, sections: sections)
}

#let render-adr(path, id: none) = {
  let adr = parse-adr(read(path))
  let status = adr.meta.at("Status", default: "")
  block(breakable: true, below: g(4))[
    #if id != none [#heading(level: 2, adr.title)#label(id)] else { heading(level: 2, adr.title) }
    #grid(
      columns: (auto, auto, 1fr), column-gutter: g(1), align: horizon,
      pill(status, color: accent),
      text(size: 8.5pt, fill: slate)[Festgehalten am #adr.meta.at("Datum", default: "") · Quelle: #inline-md(adr.meta.at("Quelle", default: ""))],
      align(right, text(size: 8pt, fill: muted, font: font-mono, path.split("/").last())),
    )
    #v(g(1))
    #for s in adr.sections {
      block(above: g(1.5), below: 0pt, breakable: true, grid(
        columns: (28mm, 1fr), column-gutter: g(2),
        label-text(s.heading),
        {
          set par(spacing: 0.7em)
          let items = ()
          for b in s.blocks {
            if b.kind == "item" { items.push(inline-md(b.text)) }
            else {
              if items.len() > 0 { list(..items); items = () }
              if b.kind == "text" { par(inline-md(b.text)) }
            }
          }
          if items.len() > 0 { list(..items) }
        },
      ))
    }
  ]
}
