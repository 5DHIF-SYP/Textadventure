#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *

= Datenmodell & Content-Format <kap-data>

#intro(
  audience: ("Content-Autoren", "Entwickler"),
  lead: [Die Welt ist vollständig in YAML beschrieben. Stabile Keys verbinden die Dateien untereinander; der Import gleicht sie beim Start mit der Datenbank ab, ohne Spielstände anzutasten.],
  topics: ([Entity-Modell], [Content-Dateien], [Kommentiertes Minimalbeispiel], [Validierungsregeln], [Autorenleitfaden]),
)

== Entity-Modell

Ein Generator liest die YAML-Dateien und erzeugt daraus @fig-entity-world und @fig-entity-story. Sie zeigen deshalb immer die Felder, die tatsächlich im Content stehen. Felder mit `→ ref` verweisen per Key auf eine andere Entität.

#diagram("entity-world", max-height: 190mm,
  caption: [Alles Räumliche hängt an der Kachel: Startpunkt, Items, Objekte und Verbindungen],
  alt: "Entity-Diagramm der Welt: World, Room, Tile, Connection, Item und Object mit ihren Feldern. Fast alle Beziehungen zeigen auf Tile.") <fig-entity-world>

#diagram("entity-story", max-height: 190mm,
  caption: [NPCs, Dialoge, Zeitpläne, Quests, Events und Rezepte verweisen auf Items und Räume],
  alt: "Entity-Diagramm der Geschichte: NPC mit Dialog und Schedule, Dialog mit DialogNode, Quest mit Objective, Event und Recipe mit Verweisen auf Item und Room.") <fig-entity-story>

Das relationale Schema leitet sich aus dem UML-Modell ab und wird als ER-Diagramm dokumentiert (#req("E12-03")). Neue Inhalte brauchen keine Schemaänderung (#req("E12-02")).

== Datenbank-Schema

Die Datenbank trennt Definitionen aus YAML von Laufzeitdaten wie Position, Sitzung und Spieluhr. Flyway legt das Schema in versionierten Migrationen an; bestehende Migrationen werden nie geändert, Erweiterungen kommen als neue Version dazu. @fig-db-schema und @tab-db-schema werden aus den Migrationen unter `Backend/src/main/resources/db/migration/` erzeugt.

#diagram("db-schema", max-height: 140mm,
  caption: [Das Datenbank-Schema nach allen Migrationen; Pfeile zeigen auf die referenzierte Tabelle],
  alt: "ER-Diagramm der PostgreSQL-Tabellen, generiert aus den Flyway-Migrationen: Welt-, Raum-, Kachel- und Verbindungsdefinitionen, gemeinsame Welt, Spielerzustand, Identität, Sitzung und Spieluhr.") <fig-db-schema>

#figure(
  caption: [Tabellen der Datenbank mit Migration und Verweisen],
  table(
    columns: (46mm, 22mm, 1fr),
    table.header[Tabelle][Migration][Verweist auf],
    ..db-schema.map(t => (raw(t.name), t.migration, if t.references.len() == 0 [–] else { t.references.map(raw).join(", ") })).flatten(),
  ),
) <tab-db-schema>

== Content-Dateien

@tab-content-files listet alle Dateien. Jede beginnt mit `schemaVersion`. Der Import prüft diese Version, bevor er Inhalte übernimmt.

#figure(
  caption: [Elf Dateien beschreiben Welt, Figuren, Abläufe und den KI-Vertrag],
  table(
    columns: (32mm, 1fr),
    table.header[Datei][Inhalt],
    [`world.yaml`], [Weltname, Startkachel und Spielzeit],
    [`rooms.yaml`], [Räume, Kacheln und Verbindungen je Richtung],
    [`items.yaml`], [Items mit Gewicht, Typ, Stapelregeln und Startort],
    [`objects.yaml`], [Objekte in Räumen, Eigenschaften und Untersuchungstext],
    [`npcs.yaml`], [NPCs mit Verweisen auf Dialog und Zeitplan],
    [`dialogs.yaml`], [Dialogknoten und Antwortmöglichkeiten],
    [`schedules.yaml`], [Wochentage, Uhrzeiten und Aufenthaltsorte],
    [`events.yaml`], [Auslöser, Bedingungen, Wahrscheinlichkeit und Aktionen],
    [`quests.yaml`], [Ziele und Belohnungen],
    [`recipes.yaml`], [Kombinationen aus Eingaben und Ergebnis],
    [`actions.yaml`], [Erlaubte KI-Aktionen und Antwortformat],
  ),
) <tab-content-files>

#note(title: [Daten, nicht Zustand])[Die YAML-Dateien sind weder Datenbankschema noch Live-Spielstand. Sie beschreiben Inhalte und Regeln; den Spielstand führt PostgreSQL.]

== Kommentiertes Minimalbeispiel

Ein Raum besteht aus Kacheln mit Koordinaten (@lst-rooms). Verbindungen nennen Start, Richtung und Ziel; eine Tür setzt man über `doorKey`.

#listing("Story/content-yaml/rooms.yaml", caption: [Ein Raum mit zwei Kacheln und einer Verbindung nach Osten]) <lst-rooms>

Items tragen Gewicht und Typ. Das Gewicht begrenzt das Inventar (#req("E05-04")). Ein Rezept verbindet zwei Items zu einem neuen (@lst-item, @lst-recipe).

#grid(
  columns: (1fr, 1fr), column-gutter: g(2),
  [#listing("Story/content-yaml/items.yaml", from: "items:", to: "initialTileKey", caption: [Ein Item mit Gewicht und Startort]) <lst-item>],
  [#listing("Story/content-yaml/recipes.yaml", from: "recipes:", to: "consumeInputs", caption: [Taschenlampe und Batterie ergeben eine funktionierende Taschenlampe]) <lst-recipe>],
)

Quests bestehen aus Zielen mit Typ und Ziel-Key. @lst-quest verlangt erst ein Item und dann ein Gespräch.

#listing("Story/content-yaml/quests.yaml", from: "quests:", to: "INTERACT_WITH_NPC", after: 2, caption: [Eine Quest mit zwei Zielen]) <lst-quest>

== Validierungsregeln

Der Import prüft alle Dateien, bevor er etwas übernimmt. Bei einem Fehler meldet er Datei und Key und bricht ab, statt teilweise zu importieren. @tab-validation listet die Regeln.

#figure(
  caption: [Validierungsregeln beim Import],
  table(
    columns: (8mm, 1fr),
    align: (right, left),
    table.header[Nr.][Regel],
    [1], [`schemaVersion` wird unterstützt; Pflichtfelder haben den erwarteten Typ.],
    [2], [Keys sind innerhalb ihres Inhaltstyps eindeutig.],
    [3], [Verweise zeigen auf existierende Inhalte: Startkachel, Verbindungen, Dialoge, Auslöser, Quest-Ziele, Rezeptergebnisse.],
    [4], [Werte liegen im erlaubten Bereich: Gewichte nicht negativ, Mengen positiv, Richtungen gültig, Wahrscheinlichkeiten zwischen 0 und 100.],
    [5], [Verbindungen und Zeitpläne sind konsistent; eine genannte Kachel gehört zum angegebenen Raum.],
    [6], [Koordinaten sind gültig, die Startkachel existiert, keine Verbindung führt ins Leere.],
    [7], [Gelöschte oder umbenannte Keys lassen keine Laufzeitdaten verwaisen.],
  ),
) <tab-validation>

#tip[Der Abgleich ist idempotent: Ein zweiter Start mit denselben Dateien ändert nichts. Gemeinsame Welt und Demo-Spieler entstehen nur, wenn sie noch fehlen.]

== Autorenleitfaden: ein Raum mit Rätsel in fünf Schritten

Das Story-Team legt neue Inhalte ohne Programmieren an (#req("E12-05")). Der Ablauf am Beispiel eines verschlossenen Raums:

+ *Raum und Kacheln anlegen.* Ergänze in `rooms.yaml` einen Raum mit eindeutigem `key`, Namen, Beschreibung und mindestens einer Kachel mit Koordinaten.
+ *Verbinden und sperren.* Verbinde eine Kachel mit einer bestehenden Kachel. Setze `doorKey`, wenn der Zugang eine Tür mit Schlüssel braucht (#req("E03-03")).
+ *Objekte und Items platzieren.* Lege in `objects.yaml` und `items.yaml` Einträge mit `roomKey` beziehungsweise `initialRoomKey` und passender Kachel an. Der Schlüssel liegt an einem anderen Ort.
+ *Rätsel verknüpfen.* Beschreibe in `recipes.yaml` Kombinationen und in `quests.yaml` die Ziele. Events in `events.yaml` reagieren etwa auf das Aufheben eines Items.
+ *Prüfen und einreichen.* Starte das Backend lokal; der Import meldet Fehler mit Datei und Key. Reiche die Änderung per Pull Request ein.

#warning[Ein Key ist eine dauerhafte ID. Benenne ihn nach dem ersten Release nicht mehr um; der Import würde die Änderung ablehnen.]

#summary(
  [Elf YAML-Dateien beschreiben die Welt; stabile Keys verbinden sie.],
  [Die Entity-Diagramme entstehen automatisch aus dem Content.],
  [Der Import validiert vollständig und bricht bei Fehlern ab.],
  [Laufzeitdaten wie Position und Inventar überschreibt er nie.],
  [Ein neuer Raum mit Rätsel braucht fünf Schritte und keine Codeänderung.],
)
