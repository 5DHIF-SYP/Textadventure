#import "../template/brand.typ": *
#import "../template/layout.typ": meta
#import "../template/components.typ": *
#import "../template/data.typ": *

= Executive Summary <kap-summary>

#intro(
  audience: ("Entscheider", "Bewerter"),
  lead: [#emph(project.name) ist ein textbasiertes Multiplayer-Adventure im Browser. Spielende erkunden eine Schule, in der ein Kult den Lehrkörper unterwandert. Eine KI übersetzt freie Eingaben, ein regelstrenger Server entscheidet.],
)

#let must = stats.requirements.by_priority.at("Must")
#kpi-row(
  kpi(str(stats.story.character_count), [Figuren], sub: [Lehrkräfte und Rosie]),
  kpi(str(stats.actions.count), [Aktionstypen], sub: [im KI-Vertrag]),
  kpi(str(stats.requirements.total), [Anforderungen], sub: [davon #must Must]),
  kpi(str(stats.content.files), [Content-Typen], sub: [YAML-Dateien]),
)
#v(g(0.5))
#kpi-row(
  kpi(size: 15pt, [< 200 ms], [Game Logic], sub: [Zielwert #req("NFR-01")]),
  kpi(size: 15pt, [95 % < 5 s], [Antwort mit KI], sub: [Zielwert #req("NFR-01")]),
  kpi(size: 15pt, [≥ 20], [Spieler gleichzeitig], sub: [Zielwert #req("NFR-03")]),
  kpi(size: 15pt, [< 60 s], [Wiederanlauf], sub: [Zielwert #req("NFR-04")]),
)

Die Kennzahlen oben stammen direkt aus Anforderungen, Content und Story; @fig-arch-glance zeigt die Architektur in einem Bild.

#v(g(0.5))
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
    arrow[JPA],
    arch-box([PostgreSQL], [Spielstand]),
    arrow(dashed: true)[Adapter],
    arch-box([Schul-KI], [nur Vorschläge]),
  ),
) <fig-arch-glance>

#summary(
  [Text-Adventure im Schulsetting mit Detektiv- und Horror-Elementen; Spieltexte auf Englisch.],
  [Klare Rollen: KI deutet, Game Logic entscheidet, PostgreSQL speichert.],
  [Version v#meta.version dieser Dokumentation beschreibt die Zielfassung des Spiels.],
)
