// Container deployment (compose.yaml at the repository root).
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
#let varrow(lbl) = block(below: 4pt, align(center)[#text(size: 10pt, fill: slate)[↓] #h(2pt) #text(size: 6.5pt, fill: slate, lbl)])

// port: published host port of the frontend (from compose.yaml)
#let deployment(port: "8367") = grid(
  columns: (0.9fr, 12mm, 3.6fr), align: horizon,
  unit([Browser], [Spielende], [Text-Oberfläche], kind: "external"),
  harrow[Port #port],
  block(
    width: 100%, inset: 8pt, radius: 8pt, fill: rgb("#FBFCFD"),
    stroke: (paint: hairline, thickness: 1pt, dash: "dashed"),
  )[
    #text(size: 7.5pt, weight: 600, fill: slate)[Docker-Host · `docker compose up -d` · Images aus GHCR · Restart `unless-stopped`]
    #v(4pt)
    #grid(
      columns: (1fr, 11mm, 1.15fr, 11mm, 1fr), align: horizon,
      unit([frontend], [nginx], [App, Proxy `/api/`]),
      harrow[`/api/`],
      unit([backend], [Spring Boot, JRE 21], [Spiellogik, Flyway], kind: "core"),
      harrow[JDBC],
      unit([database], [PostgreSQL 17], [Volume `database-data`], kind: "store"),
    )
    #v(2pt)
    #grid(
      columns: (1fr, 11mm, 1.15fr, 11mm, 1fr),
      [], [], varrow[nur lesen], [], [],
      [], [], unit([Story/content-yaml], [Bind-Mount], [world.yaml, rooms.yaml]), [],
      align(center, text(size: 6.8pt, fill: slate)[Schul-KI: geplant,\ angebunden über das Backend]),
    )
  ],
)
