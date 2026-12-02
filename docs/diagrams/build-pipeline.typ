// Build pipelines for the application and the documentation.
// Drawn in Typst instead of D2 to keep the two lanes compact and readable.
#import "../template/brand.typ": *

#let node(body, kind: "job") = box(
  inset: (x: 7pt, y: 6pt), radius: if kind == "trigger" { 10pt } else { 4pt },
  fill: if kind == "artifact" { accent-tint } else { white },
  stroke: if kind == "artifact" { 1.2pt + accent } else if kind == "trigger" { 1pt + slate } else { 0.7pt + muted },
  align(center, text(size: 7.8pt, fill: ink, weight: if kind == "job" { 500 } else { 600 }, body)),
)
#let arrow(lbl: none) = box(width: 100%, align(center + horizon, {
  if lbl != none { text(size: 6.5pt, fill: slate, style: "italic", lbl); linebreak() }
  text(size: 9pt, fill: slate)[→]
}))

#let lane(title, nodes) = block(
  width: 100%, inset: (x: 8pt, top: 6pt, bottom: 9pt), radius: 6pt,
  fill: rgb("#FBFCFD"), stroke: 0.7pt + hairline,
)[
  #text(size: 7.5pt, weight: 600, fill: slate, title)
  #v(2pt)
  #let cols = ()
  #for (i, n) in nodes.enumerate() {
    if i > 0 { cols.push(9mm) }
    cols.push(1fr)
  }
  #grid(columns: cols, align: horizon,
    ..nodes.enumerate().map(((i, n)) => {
      let cells = ()
      if i > 0 { cells.push(arrow(lbl: n.at("edge", default: none))) }
      cells.push(node(n.body, kind: n.at("kind", default: "job")))
      cells
    }).flatten()
  )
]

#let build-pipeline() = stack(spacing: 8pt,
  lane([Anwendung · `.github/workflows/release.yml`], (
    (body: [Push / PR\ auf `main`], kind: "trigger"),
    (body: [Backend\ `mvnw verify`]),
    (body: [Frontend\ lint + build]),
    (body: [Version\ bestimmen]),
    (body: [Docker-\ Image]),
    (body: [ghcr.io +\ Release], kind: "artifact", edge: [nur Push]),
  )),
  lane([Dokumentation · `.github/workflows/docs.yml`], (
    (body: [Manuell\ „Run workflow“], kind: "trigger"),
    (body: [Generatoren]),
    (body: [Diagramme\ (D2)]),
    (body: [PDF\ (Typst)]),
    (body: [Prüfungen\ Text, Links]),
    (body: [PDF-Artefakt,\ Doku-Release], kind: "artifact", edge: [bei Tag]),
  )),
)
