#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *

= Grenzen, Risiken & Roadmap <kap-roadmap>

#intro(
  audience: ("Entscheider", "Entwickler"),
  lead: [Das Spiel setzt bewusst Grenzen: Text statt Karte, Englisch zuerst, ein Server als einzige Wahrheit. Die größten Risiken liegen bei der externen KI und bei gleichzeitigen Aktionen in der gemeinsamen Welt.],
  topics: ([Grenzen], [Technische Schulden], [Risiken], [Roadmap nach Meilensteinen]),
)

== Grenzen

- Es gibt keine dauerhaft sichtbare Karte; die Welt entsteht nur über Text (#req("E13-03")).
- Die erste Version ist nur auf Englisch; Texte sind aber nicht fest im Code (#req("E13-02")).
- Freie Eingaben brauchen die Schul-KI. Ohne sie versteht das Spiel nur die Formen, die der Parser kennt.
- Die Leistungs- und Kapazitätswerte sind Vorschläge und werden mit dem Auftraggeber abgestimmt (#req("NFR-01")–#req("NFR-04")).

== Technische Schulden

#table(
  columns: (36mm, 1fr),
  table.header[Stelle][Beschreibung],
  [Release-Image], [Der Release-Workflow baut ein kombiniertes Image aus Frontend und Backend. Der Betrieb sieht getrennte Container vor (#req("E15-01")).],
  [Entwicklungs-Compose], [Die lokale Compose-Datei enthält Zugangsdaten als Klartext für die Entwicklung. Für den Betrieb kommen sie aus Secrets (#req("E15-03")).],
  [CI-Auslöser], [Die Anwendungs-CI läuft für Pushes und Pull Requests auf `main`, nicht für jeden Branch (#req("E15-06")).],
)

== Risiken

@tab-risks bewertet die Wahrscheinlichkeit als Einschätzung auf drei Stufen. Jede Gegenmaßnahme ist bereits in der Architektur verankert.

#let lvl(s) = {
  let c = if s == "hoch" { status.danger.bar } else if s == "mittel" { status.warning.bar } else { status.note.bar }
  pill(s, color: c)
}
#figure(
  caption: [Risiken mit Einschätzung und Gegenmaßnahme],
  table(
    columns: (9mm, 1fr, 18mm, 1.2fr),
    table.header[Nr.][Risiko][Wahrsch.][Gegenmaßnahme],
    [R1], [Die Schul-KI ist langsam, begrenzt oder nicht erreichbar.], lvl("mittel"), [Parser zuerst, Timeouts, begrenzte Wiederholungen, verständliche Meldung (#req("NFR-13")).],
    [R2], [Eine Eingabe versucht, Regeln per Prompt-Injection zu umgehen.], lvl("hoch"), [Schema-Prüfung, Key-Auflösung gegen den Serverzustand, KI ohne Schreibrechte (@adr-0002).],
    [R3], [Zwei Spielende greifen gleichzeitig nach einem einmaligen Item.], lvl("mittel"), [Transaktionen, Eindeutigkeitsregeln und Sperren in PostgreSQL (#req("E10-04")).],
    [R4], [Eine Content-Änderung verwaist Laufzeitdaten.], lvl("niedrig"), [Import lehnt unsichere Änderungen ab; Umbenennungen nur per Migration.],
    [R5], [Ein Questschritt braucht Sticker, obwohl Währung erst später kommt.], lvl("hoch"), [Story-Team legt für die erste Version einen alternativen Weg zu den Musical-Tickets fest.],
    [R6], [Datenverlust nach Absturz oder Fehlbedienung.], lvl("niedrig"), [Persistentes Volume, Transaktionen, regelmäßige Backups (#req("E11-06")).],
  ),
) <tab-risks>

== Roadmap nach Meilensteinen

Die Roadmap folgt Meilensteinen, nicht Wünschen. Jeder Meilenstein endet mit Tests und aktualisierter Dokumentation.

#let milestone(n, title, items) = block(
  width: 100%, breakable: false, inset: (left: g(2), y: g(1)),
  stroke: (left: 2pt + if n == 1 { accent-fill } else { hairline }),
)[
  #text(font: font-mono, size: 8pt, fill: accent, weight: 700)[M#n] #h(6pt) #text(weight: 700, title)
  #v(-2pt)
  #set text(size: 9.5pt)
  #for it in items [- #it]
]

#milestone(1, [Spielbarer Kern], (
  [Spring Boot mit PostgreSQL, Flyway und Docker Compose.],
  [Kleine Kachelkarte aus YAML mit Startkachel; sicherer Abgleich beim Start.],
  [Gemeinsame Welt, Demo-Spieler und Uhr-Anker bleiben über Neustarts erhalten.],
  [REST-Befehle `look` und Bewegung um eine Kachel; Ansicht mit Spielzeit.],
  [Tests für Parser, Richtungen, Blockaden, Import, Neustart und Zeitskala.],
))
#milestone(2, [Vollständiges Produkt], (
  [KI-Deutung freier Eingaben mit sicherer Rückfallebene (#req("E01")).],
  [Schlüssel und Räume, Objekte, Inventar, NPCs, Events und Quests (#req("E03")–#req("E09")).],
  [Mehrspieler in Echtzeit mit Server-Push (#req("E10"), #req("E13-08")).],
  [Getrennte Container mit Restart-Policy und Secrets (#req("E15")).],
))
#milestone(3, [Spätere Releases], (
  [Survival-Werte, Credits und Shops, Karte am Haupteingang (#req("E18-01")–#req("E18-04")).],
  [Versteckte Portale, zusätzliche Figuren, umfangreichere Zeitpläne (#req("E18-05")–#req("E18-07")).],
  [Weitere ASCII-Animationen und Sprachen (#req("E18-08"), #req("E12-06")).],
))

#summary(
  [Grenzen sind gewollt: Text statt Karte, Englisch zuerst, Server als einzige Wahrheit.],
  [Drei technische Schulden betreffen Release-Image, lokale Zugangsdaten und CI-Auslöser.],
  [Größte Risiken: Prompt-Injection und die Währungsabhängigkeit der ersten Questline.],
  [Drei Meilensteine: spielbarer Kern, vollständiges Produkt, spätere Releases.],
)
