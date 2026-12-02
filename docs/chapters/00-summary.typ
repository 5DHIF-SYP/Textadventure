#import "../template/brand.typ": *
#import "../template/layout.typ": meta
#import "../template/components.typ": *
#import "../template/data.typ": *

= Executive Summary <kap-summary>

#intro(
  audience: ("Entscheider", "Bewerter"),
  lead: [#emph(project.name) ist ein textbasiertes Multiplayer-Adventure im Browser. Spielende erkunden eine Schule, in der ein Kult den Lehrkörper unterwandert. Eine KI übersetzt freie Eingaben, ein regelstrenger Server entscheidet.],
)

#grid(
  columns: (1fr, 1fr), column-gutter: g(3),
  [
    #subhead[Was das Spiel ausmacht]
    - *Freie Eingabe:* Die KI macht aus Text genau eine Aktion.
    - *Server entscheidet:* Nur die Game Logic ändert den Spielstand.
    - *Gemeinsame Welt:* persistent, mit beschleunigter Uhr.
    - *Inhalte als Daten:* Das Story-Team arbeitet in YAML.
  ],
  [
    #subhead[Technik auf einen Blick]
    #set text(size: 9.5pt)
    #table(
      columns: (auto, 1fr),
      table.header[Schicht][Technologie],
      [Frontend], [React 19, TypeScript, Vite],
      [Backend], [Java 21, Spring Boot 3.5],
      [Daten], [PostgreSQL 17, Flyway],
      [KI], [Schul-KI über Adapter],
      [Betrieb], [Docker Compose, GitHub Actions],
    )
  ],
)

@fig-arch-glance zeigt, wie die Teile zusammenspielen.

#let arch-box(title, sub, accent-box: false) = block(
  width: 100%, inset: (x: g(1), y: g(1)), radius: 5pt,
  fill: if accent-box { accent-tint } else { white },
  stroke: if accent-box { 1.2pt + accent } else { 0.7pt + hairline },
)[
  #align(center)[#text(weight: 700, size: 9pt, title) \ #text(size: 7.5pt, fill: slate, sub)]
]
#let arrow(lbl, dashed: false) = align(center + horizon)[#text(size: 6.5pt, fill: slate, lbl) \ #text(fill: slate, size: 11pt)[#if dashed [⇢] else [⟶]]]
#figure(
  kind: image, supplement: [Abb.],
  caption: [Architektur auf einen Blick: Nur das Backend kennt KI und Datenbank],
  grid(
    columns: (1fr, 13mm, 1.25fr, 13mm, 1fr, 13mm, 0.9fr), align: horizon, column-gutter: 3pt,
    arch-box([Frontend], [React · Eingabe, Verlauf]),
    arrow[REST, Push],
    arch-box([Backend], [Parser · Game Logic · Uhr], accent-box: true),
    arrow[JDBC],
    arch-box([PostgreSQL], [Spielstand]),
    arrow(dashed: true)[Adapter],
    arch-box([Schul-KI], [nur Vorschläge]),
  ),
) <fig-arch-glance>

#summary(
  [Text-Adventure im Schulsetting, Spieltexte auf Englisch.],
  [KI deutet, Game Logic entscheidet, PostgreSQL speichert.],
  [Das Fundament steht; den Stand je Bereich zeigt @app-status.],
)
