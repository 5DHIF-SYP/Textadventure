// Deployment on Kubernetes (k8s/textadventure.yaml).
// Drawn in Typst instead of D2 to keep the labels readable on A4.
#import "../template/brand.typ": *

#let unit(title, tech, body, kind: "container") = block(
  width: 100%, inset: (x: 8pt, y: 7pt), radius: if kind == "store" { 10pt } else { 5pt },
  fill: if kind == "core" { accent-tint } else if kind == "external" { surface } else { white },
  stroke: if kind == "core" { 1.2pt + accent } else if kind == "external" { (paint: muted, thickness: 0.8pt, dash: "dashed") } else { 0.8pt + slate },
  align(center)[
    #text(size: 8.5pt, weight: 700, fill: ink, title) \
    #text(size: 7pt, fill: slate, tech) \
    #text(size: 7pt, fill: ink, body)
  ],
)
#let harrow(lbl) = align(center + horizon)[#text(size: 6.5pt, fill: slate, lbl) \ #text(size: 10pt, fill: slate)[⟶]]
#let uarrow(lbl) = pad(top: 6pt, bottom: 5pt, align(center)[#text(size: 10pt, fill: slate)[↑] #h(2pt) #text(size: 6.5pt, fill: slate, lbl)])

// k: generated data of the manifest (docs/generated/k8s.json)
#let deployment(k) = {
  let w(name) = k.workloads.find(x => x.name == name)
  let fe = w("frontend")
  let be = w("backend")
  let db = w("database")
  grid(
    columns: (0.9fr, 12mm, 3.6fr), align: horizon,
    unit([Browser], [Spielende], [Text-Oberfläche], kind: "external"),
    harrow[Port #fe.port],
    block(
      width: 100%, inset: 8pt, radius: 8pt, fill: rgb("#FBFCFD"),
      stroke: (paint: hairline, thickness: 1pt, dash: "dashed"),
    )[
      #text(size: 7.5pt, weight: 600, fill: slate)[Kubernetes (k3s) · #raw(k.file) · Zugangsdaten in Secrets]
      #v(4pt)
      #grid(
        columns: (1fr, 11mm, 1.15fr, 11mm, 1fr), align: horizon,
        unit([frontend], [#fe.kind · nginx], [Service #fe.service_type :#fe.port]),
        harrow[`/api/`],
        unit([backend], [#be.kind · Java 21], [Spiellogik, Flyway, Inhalte im Image], kind: "core"),
        harrow[JDBC],
        unit([database], [#db.kind · PostgreSQL 17], [Volume #db.storage.replace("Gi", " GiB")], kind: "store"),
      )
      #grid(
        columns: (1fr, 11mm, 1.15fr, 11mm, 1fr),
        grid.cell(colspan: 3, uarrow[Rolling Update ohne Ausfallzeit für frontend und backend]),
        [], [],
        grid.cell(colspan: 3, unit([Keel], [Update-Dienst im Cluster], [prüft alle #be.keel_poll.replace("m", " min") die Images in GHCR])),
        [],
        align(center, text(size: 6.8pt, fill: slate)[Schul-KI: geplant,\ angebunden über das Backend]),
      )
    ],
  )
}
