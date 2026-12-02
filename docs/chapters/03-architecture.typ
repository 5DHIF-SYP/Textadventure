#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *

= Systemarchitektur <kap-arch>

#intro(
  audience: ("Entwickler", "Betrieb"),
  lead: [Das System ist ein modularer Monolith mit drei Laufzeitbausteinen: Frontend, Backend und Datenbank. Die Game Logic im Backend ist die einzige Instanz, die den Spielstand ändert.],
  topics: ([Systemkontext], [Komponenten und Zuständigkeiten], [Abhängigkeitsregeln], [Architekturmuster], [Repository-Struktur]),
)

== Systemkontext

@fig-context zeigt das System von außen. Spielende nutzen es über den Browser. Das Story-Team pflegt Inhalte als YAML-Dateien im Repository. Die Schul-KI ist das einzige externe System; sie deutet Eingaben, die der Parser nicht erkennt.

#diagram("context", width: 100%,
  caption: [Die KI ist ein externer Dienst, der nur Vorschläge liefert],
  alt: "Kontextdiagramm mit Spieler, Story-Team, Content-Dateien, dem System Answer Key und der Schul-KI.") <fig-context>

#decision(title: [KI deutet, Game Logic entscheidet])[Die KI ändert nie direkt den Spielstand. Sie liefert eine strukturierte Aktion, die das Backend prüft.]

== Komponenten und Zuständigkeiten

Das Backend gliedert sich in fachliche Pakete unter `at.htl.textadventure`. @fig-components ordnet sie in Schichten von der Eingabe bis zu den Daten. Paketnamen und Klassenzahlen stammen aus dem aktuellen Code; der KI-Adapter ist gestrichelt, weil er geplant ist. @tab-components nennt die Zuständigkeit und die tatsächlichen Abhängigkeiten jedes Pakets, gelesen aus den Imports.

#let pkg(name) = packages.find(p => p.name == name)
#let cell(name, key: false, planned: false) = {
  let p = pkg(name)
  block(
    width: 100%, inset: (x: 6pt, y: 7pt), radius: 4pt,
    fill: if key { accent-tint } else { white },
    stroke: if key { 1.1pt + accent } else if planned { (paint: muted, thickness: 0.8pt, dash: "dashed") } else { 0.7pt + slate },
    align(center)[
      #set text(hyphenate: false)
      #text(size: 9pt, weight: 700, font: font-mono, name) \
      #text(size: 7.5pt, fill: slate)[#if planned [geplant] else [#p.classes Klassen]]
    ],
  )
}
#let layer(title, cells) = grid(columns: (24mm, 1fr), column-gutter: 8pt, align: horizon,
  text(size: 7.5pt, weight: 600, fill: slate, tracking: 0.08em, upper(title)),
  grid(columns: (1fr,) * cells.len(), column-gutter: 6pt, ..cells))
#let down = grid(columns: (24mm, 1fr), column-gutter: 8pt, [], align(center, text(size: 10pt, fill: slate)[↓]))
#figure(kind: image, supplement: [Abb.],
  caption: [Die Pakete des Backends in Schichten; grün die Domäne ohne Abhängigkeiten zu anderen Paketen],
  stack(spacing: 5pt,
    layer([Eingang], (cell("api"), cell("realtime"))),
    down,
    layer([Ablauf], (cell("application"), cell("config"))),
    down,
    layer([Deutung], (cell("command"), block(width: 100%, inset: (x: 6pt, y: 7pt), radius: 4pt,
      stroke: (paint: muted, thickness: 0.8pt, dash: "dashed"),
      align(center)[#text(size: 9pt, weight: 700, font: font-mono)[ai] \ #text(size: 7.5pt, fill: slate)[geplant]]))),
    down,
    layer([Spielregeln], (cell("engine"), cell("domain", key: true), cell("time"))),
    down,
    layer([Daten], (cell("worlddefinition"), cell("persistence"))),
  ),
) <fig-components>

#figure(
  caption: [Zuständigkeit und Abhängigkeiten der Pakete, Abhängigkeiten generiert aus den Imports],
  table(
    columns: (30mm, 1fr, 1fr),
    table.header[Paket][Zuständigkeit][Nutzt],
    [Frontend], [Nimmt Eingaben an und zeigt den Textverlauf; es enthält keine Spiellogik (#req("E13-09")).], [HTTP-Schnittstelle],
    ..packages.map(p => (raw(p.name), p.purpose,
      text(size: 8pt, if p.depends_on.len() == 0 [–] else { p.depends_on.map(raw).join(", ") }))).flatten(),
    [`ai`], [Kapselt die Schul-KI hinter einem Adapter und prüft deren Antworten (geplant).], [–],
  ),
) <tab-components>

== Abhängigkeitsregeln

Drei Regeln halten die Architektur stabil:

+ Die Domäne hängt nicht von React, HTTP-Controllern, KI-SDKs oder globalem, veränderlichem Zustand ab.
+ Nur das Backend greift auf die Datenbank zu. Weder KI noch Frontend lesen oder schreiben dort (#req("E12-04")).
+ Clients senden Anfragen, nie Zustand. Der Server übernimmt Client-Daten nie direkt als Spielstand (#req("NFR-05")).

== Architekturmuster

#table(
  columns: (36mm, 1fr),
  table.header[Muster][Einsatz im Projekt],
  [Modularer Monolith], [Ein Spring-Boot-Dienst mit klaren Paketgrenzen statt Microservices; keine zusätzlichen Queues oder Broker ohne konkrete Anforderung.],
  [Command], [Jede Eingabe wird zu genau einer typisierten Aktion wie `MOVE` oder `TALK`. Handler führen sie aus.],
  [Adapter], [Der KI-Zugang liegt hinter einer austauschbaren Schnittstelle (#req("E14-03")).],
  [Autoritativer Server], [Die Game Logic entscheidet jeden Konflikt, etwa wer ein einmaliges Item erhält (#req("E10-04")).],
  [Daten statt Code], [Räume, Items, NPCs, Quests und Events sind Inhalte, keine Klassen (#req("NFR-08")).],
  [Zustandsautomat], [Eingaben, Quests und Events durchlaufen definierte Zustände (@kap-engine).],
)

#decision(title: [Modularer Monolith])[Das Backend ist ein einzelner Spring-Boot-Dienst mit fachlichen Paketen.]

== Repository-Struktur

Code, Inhalte und Dokumentation liegen in einem Repository. Jeder Bereich hat einen eigenen Ordner und eine eigene README.

#shell(caption: [Kommentierte Ordnerstruktur des Repositorys])[
```
.
├── AGENTS.md                   Regeln für Umsetzung, Tests und Doku
├── functional-requirements.md  Anforderungsliste mit IDs
├── Makefile                    Befehle für die Dokumentation
├── compose.yaml                drei Container mit Docker Compose
├── example.env                 Vorlage für die Zugangsdaten
├── k8s/                        Betrieb auf Kubernetes (k3s, Keel)
├── Backend/                    Spring Boot, Maven-Wrapper
│   └── src/main/java/at/htl/textadventure/
│       ├── api/  application/  command/  engine/
│       ├── domain/  worlddefinition/  time/
│       └── persistence/  realtime/  config/
├── Frontend/                   React, Vite, Tests
├── Story/
│   ├── Main_Plot/              Handlung
│   ├── Prerequisites/          Mechaniken und Währung
│   ├── Characters/             Figurenprofile (9 Ordner)
│   └── content-yaml/           Spielinhalte als YAML
├── Docker/                     Images für backend und frontend
├── docs/                       Diese Dokumentation (Typst, D2)
└── .github/workflows/          CI für Anwendung und Doku
```
]

#summary(
  [Drei Laufzeitbausteine: Frontend, Backend, PostgreSQL; die Schul-KI ist extern.],
  [Fachliche Pakete im Backend; die Domäne hängt von keinem anderen Paket ab.],
  [Nur die Game Logic ändert den Spielstand; nur das Backend spricht mit der Datenbank.],
  [Muster: modularer Monolith, Command, Adapter, autoritativer Server, Daten statt Code.],
)
