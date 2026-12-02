// Build pipelines for the application and the documentation.
// The application lane is generated from .github/workflows/release.yml
// (docs/generated/ci.json); drawn in Typst to keep it compact on A4.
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

#let lane(title, stages) = block(
  width: 100%, inset: (x: 8pt, top: 6pt, bottom: 9pt), radius: 6pt,
  fill: rgb("#FBFCFD"), stroke: 0.7pt + hairline,
)[
  #text(size: 7.5pt, weight: 600, fill: slate, title)
  #v(2pt)
  #let cols = ()
  #for (i, n) in stages.enumerate() {
    if i > 0 { cols.push(12mm) }
    cols.push(1fr)
  }
  #grid(columns: cols, align: horizon,
    ..stages.enumerate().map(((i, st)) => {
      let cells = ()
      if i > 0 { cells.push(arrow(lbl: st.at("edge", default: none))) }
      // a stage is one node or several stacked nodes (parallel jobs / matrix)
      let nodes = st.nodes.map(n => node(n.body, kind: n.at("kind", default: "job")))
      cells.push(stack(spacing: 4pt, ..nodes))
      cells
    }).flatten()
  )
]

#let build-pipeline(ci) = {
  let job(name) = ci.jobs.find(j => j.name == name)
  let images = job("images")
  stack(spacing: 8pt,
    lane([Anwendung · `.github/workflows/release.yml` · Push und Pull Request auf `main`], (
      (nodes: ((body: [Push / PR\ auf `main`], kind: "trigger"),)),
      (nodes: ((body: [`test`\ Backend, Frontend]), (body: [`version`\ nächster Tag]))),
      (nodes: images.matrix.map(m => (body: [`images`\ #m]))),
      (nodes: ((body: [GHCR + GitHub\ Release], kind: "artifact"),), edge: [nur Push]),
    )),
    lane([Dokumentation · `.github/workflows/docs.yml`], (
      (nodes: ((body: [Manuell\ „Run workflow“], kind: "trigger"),)),
      (nodes: ((body: [Generatoren]),)),
      (nodes: ((body: [Diagramme\ (D2)]),)),
      (nodes: ((body: [PDF\ (Typst)]),)),
      (nodes: ((body: [Prüfungen\ Text, Links]),)),
      (nodes: ((body: [PDF-Artefakt,\ Doku-Release], kind: "artifact"),), edge: [bei Tag]),
    )),
  )
}
