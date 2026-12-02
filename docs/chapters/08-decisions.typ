#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/adr.typ": render-adr

= Architekturentscheidungen (ADRs) <kap-adr>

#intro(
  audience: ("Entwickler", "Bewerter"),
  lead: [Vier Entscheidungen prägen das System: der modulare Monolith, die KI als reiner Übersetzer, Inhalte als YAML und die Bewegung auf Kacheln. Jede steht als eigene Datei unter `docs/adr/` und folgt demselben Schema.],
  topics: ([Übersicht], [ADR-0001 bis ADR-0004], [Vorlage für neue ADRs]),
)

== Übersicht

#table(
  columns: (22mm, 1fr, 24mm),
  table.header[ADR][Entscheidung][Status],
  [@adr-0001], [Modularer Spring-Boot-Monolith], [Angenommen],
  [@adr-0002], [KI deutet, Game Logic entscheidet], [Angenommen],
  [@adr-0003], [Inhalte als YAML mit stabilen Keys], [Angenommen],
  [@adr-0004], [Kachelbasierte Bewegung], [Angenommen],
)

Jeder Eintrag nennt Kontext, Entscheidung, Alternativen, Konsequenzen, Status und Datum. Das Datum gibt an, wann die Entscheidung im Repository festgehalten wurde.

#render-adr("/docs/adr/0001-modularer-monolith.md", id: "adr-0001")
#render-adr("/docs/adr/0002-ki-nur-als-uebersetzer.md", id: "adr-0002")
#render-adr("/docs/adr/0003-inhalte-als-yaml.md", id: "adr-0003")
#render-adr("/docs/adr/0004-kachelbasierte-bewegung.md", id: "adr-0004")

== Neue Entscheidungen festhalten

Neue ADRs beginnen als Kopie von `docs/adr/0000-vorlage.md` und erhalten die nächste freie Nummer. Abgelöste Entscheidungen bleiben stehen und verweisen auf ihre Nachfolger.

#summary(
  [Vier ADRs dokumentieren die tragenden Entscheidungen.],
  [Schema: Kontext, Entscheidung, Alternativen, Konsequenzen, Status, Datum.],
  [ADRs liegen als Markdown im Repository und erscheinen automatisch im PDF.],
)
