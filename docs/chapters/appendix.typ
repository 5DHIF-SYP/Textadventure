#import "../template/brand.typ": *
#import "../template/layout.typ": meta
#import "../template/components.typ": *
#import "../template/data.typ": *

= Anhang <appendix>

#intro(
  audience: ("Alle",),
  lead: [Der Anhang dient zum Nachschlagen. Befehlsreferenz, Konfiguration und Anforderungsliste erzeugt der Build direkt aus Code und Content.],
)

== Befehlsreferenz <app-commands>

@tab-commands entsteht aus dem `outputSchema` in `actions.yaml`. Beispiele und Quellen stammen aus der Anforderungsliste. Pflichtfelder sind fett gesetzt.

#figure(
  caption: [Alle Aktionstypen des KI-Vertrags mit Feldern, Beispiel und Wirkung],
  table(
    columns: (28mm, 1fr, 1fr, 1fr),
    table.header[Aktion][Felder][Beispiel][Wirkung],
    ..commands.map(c => (
      raw(c.type),
      if c.fields.len() == 0 { text(fill: muted)[–] } else {
        c.fields.map(f => [#if f.required [*#raw(f.name)*] else [#raw(f.name)]#if f.hint != "" [ #text(size: 7.5pt, fill: slate)[(#f.hint)]]]).join(linebreak())
      },
      [#c.example #text(size: 7.5pt, fill: slate)[#c.source]],
      c.effect,
    )).flatten()
  ),
) <tab-commands>

Ergänzend verlangt die Anforderungsliste diese Befehle der Benutzeroberfläche:

#table(
  columns: (36mm, 1fr, 22mm),
  table.header[Befehl][Wirkung][Quelle],
  [`show inventory`], [Zeigt das Inventar im ASCII-Rahmen mit Gewicht.], [#req("E05-02")],
  [Hilfe], [Erklärt, wie das Spiel funktioniert.], [#req("E13-11")],
  [Spielzeit abfragen], [Nennt die aktuelle Uhrzeit und das Datum im Spiel.], [#req("E08-06")],
  [Quests anzeigen], [Listet aktive Quests und ihre Ziele.], [#req("E09-06")],
)

== Glossar <app-glossary>

#let term(name, body) = grid(
  columns: (34mm, 1fr), column-gutter: g(2), row-gutter: 0pt,
  text(weight: 600, name), body,
)
#set par(spacing: 0.9em)
#term[Aktion][Strukturiertes Ergebnis einer Eingabe, etwa `MOVE EAST`. Nur Aktionen erreichen die Game Logic.]
#term[ADR][Architecture Decision Record; kurze, versionierte Beschreibung einer Architekturentscheidung.]
#term[Content][Inhalte des Spiels in YAML: Räume, Items, NPCs, Quests, Events, Rezepte.]
#term[DS / LS][Dixi-Sticker und Lumbus-Sticker, die Währung der Story. 10 LS ergeben 1 DS.]
#term[Event][Auslöser und Aktion; fest oder zufällig mit einstellbarer Wahrscheinlichkeit.]
#term[Game Logic][Teil des Backends, der Regeln prüft und als einziger den Spielstand ändert.]
#term[Item][Gegenstand mit Gewicht, der ins Inventar passt und kombiniert werden kann.]
#term[Kachel][Kleinste begehbare Einheit der Welt. Die Spielfigur bewegt sich je Befehl um eine Kachel.]
#term[Key][Stabile, eindeutige ID eines Inhalts, etwa `main-hall-0-0`.]
#term[NPC][Nicht-Spieler-Figur mit Dialog, Ort und optionalem Zeitplan.]
#term[Objekt][Fester Bestandteil eines Raums, etwa die Tafel; kann untersucht werden.]
#term[Quest][Aufgabe aus einem oder mehreren Zielen mit Belohnung; Status pro Spieler.]
#term[Raum][Benannter Bereich aus einer oder mehreren Kacheln mit Beschreibung und Zugangsregeln.]
#term[Rezept][Regel, die zwei Items oder ein Item und ein Objekt zu einem Ergebnis kombiniert.]
#term[Reset][Rücksetzen der Spielfigur; kostet Spielzeit und Sticker.]
#term[Spielfigur][Die von einer spielenden Person gesteuerte Figur.]
#term[Upsert][Einfügen oder Aktualisieren per Key; Grundlage des Content-Abgleichs.]
#term[Zoned][Folge eines verpassten Mathe-Unterrichts: zusätzlicher Zeitverlust.]

== Lösungsweg Kapitel 1 <app-walkthrough>

#danger(title: [Spoiler])[Dieser Abschnitt verrät die vollständige Lösung der ersten Questline.]

+ In der Mathestunde kündigt WL den normierten Test an; SC erwähnt das Lösungsblatt.
+ Das Flaschendrehen bestimmt die Spielfigur; sie wird aus der Klasse geschickt.
+ Lehrkräfte befragen und die Schule erkunden, bis feststeht, in welchem Lehrerzimmer das Blatt liegt.
+ Das Schloss des Lehrerzimmers so manipulieren, dass es nicht ganz schließt. Nicht erwischt werden.
+ Feststellen, dass das Lösungsblatt oben auf einem Regal liegt.
+ Mit GU sprechen: Er erwähnt eine Leiter im Bunker.
+ HU fragen: LR hat den Bunkerschlüssel.
+ DS und LS über Nebenquests und Funde sammeln; bei Rosie Musical-Tickets tauschen.
+ LR die Tickets schenken, eine Ausrede vorbringen und versprechen, den Schlüssel zurückzubringen.
+ Den Bunker öffnen, die kaputte Leiter mit dem vorhandenen Material reparieren.
+ Mit der Leiter auf das Regal steigen und das Lösungsblatt holen.
+ Den Schlüssel an LR zurückgeben. Damit ist die Questline abgeschlossen.

== Konfigurationsreferenz <app-config>

Ein Generator liest die Werte aus `application.properties`, den Compose-Dateien, den Dockerfiles und `world.yaml`. Geheimnisse erscheinen nicht im Klartext (@tab-config).

#figure(
  caption: [Alle Konfigurationsparameter mit Standardwert, Typ, Zweck und Quelle],
  table(
    columns: (1.4fr, 0.9fr, 16mm, 1.3fr),
    table.header[Parameter][Standard][Typ][Zweck und Quelle],
    ..config-rows.map(r => (
      text(size: 8pt, raw(r.key)), text(size: 8pt, raw(r.default)), r.type,
      [#r.purpose \ #text(size: 7.5pt, fill: muted, r.source)],
    )).flatten()
  ),
) <tab-config>

== Anforderungsübersicht <app-requirements>

Die Liste stammt aus `functional-requirements.md`. Sie ist nach Bereichen gruppiert und dient als Verweisziel für die IDs im Text.

#{
  set text(size: 8.5pt)
  table(
    columns: (15mm, 1fr, 13mm, 20mm),
    table.header[ID][Anforderung][Prio.][Teams],
    ..requirements.map(r => (raw(r.id), text(lang: "en", r.text), r.priority, r.teams.join(", "))).flatten()
  )
}

== Lizenzen der Abhängigkeiten

#table(
  columns: (1fr, 34mm),
  table.header[Komponente][Lizenz],
  [Spring Boot, Spring Framework], [Apache-2.0],
  [React, Vite, oxlint], [MIT],
  [TypeScript], [Apache-2.0],
  [PostgreSQL], [PostgreSQL License],
  [nginx], [BSD-2-Clause],
  [Eclipse Temurin (OpenJDK)], [GPL-2.0 mit Classpath Exception],
  [Inter, JetBrains Mono (Schriften dieses Dokuments)], [SIL OFL 1.1],
  [Typst (Satz dieses Dokuments)], [Apache-2.0],
  [D2 (Diagramme dieses Dokuments)], [MPL-2.0],
)

== Quellen

#table(
  columns: (1fr, 1fr),
  table.header[Quelle][Inhalt],
  [`functional-requirements.md`], [Anforderungen mit IDs und Prioritäten],
  [`AGENTS.md`], [Architekturrichtung, Regeln, Meilenstein],
  [`Project_Overview.md`], [Projektüberblick und Qualitätsziele],
  [`Story/Main_Plot/Notes.md`], [Handlung, Mechaniken, Währung, Kapitel 1],
  [`Story/Characters/*/Character_traits.md`], [Figurenprofile],
  [`Story/content-yaml/`], [Content-Format und Beispieldaten],
  [`.github/workflows/release.yml`], [Build- und Release-Pipeline],
  [#link(project.repo)[github.com/5DHIF-SYP/Textadventure]], [Repository],
  [#link("https://arc42.org")[arc42.org]], [Gliederungsvorbild für Architekturdokumentation],
  [#link("https://c4model.com")[c4model.com]], [Notation für Kontext- und Komponentendiagramme],
)

== Verzeichnisse

#subhead[Abbildungen]
#outline(title: none, target: figure.where(kind: image))
#subhead[Tabellen]
#outline(title: none, target: figure.where(kind: table))
#subhead[Listings]
#outline(title: none, target: figure.where(kind: raw))

#if show-measured [
  == Repository-Kennzahlen

  Stand des Commits #raw(meta.commit), erzeugt am #meta.date.

  #table(
    columns: (1fr, 24mm),
    align: (left, right),
    table.header[Kennzahl][Wert],
    [Testmethoden im Backend], [#stats.tests.backend_test_methods],
    [Codezeilen Java (ohne Leerzeilen)], [#fmt(stats.loc.java)],
    [Codezeilen TypeScript (ohne Leerzeilen)], [#fmt(stats.loc.typescript)],
    [Zeilen YAML-Content], [#fmt(stats.loc.yaml)],
    [Räume / Kacheln im Content], [#stats.content.rooms / #stats.content.tiles],
    [Items / Objekte / NPCs im Content], [#stats.content.items / #stats.content.objects / #stats.content.npcs],
  )
]
