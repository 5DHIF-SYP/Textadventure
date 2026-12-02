#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *

= Einleitung & Ziele <kap-intro>

#intro(
  audience: ("Entscheider", "Bewerter", "Entwickler"),
  lead: [Das Projekt entsteht im SYP-Unterricht des Jahrgangs DHIF22. Es soll zeigen, dass eine KI-gestützte Spielsteuerung und ein streng regelbasierter Server zusammen ein nachvollziehbares Spiel ergeben.],
  topics: ([Motivation und Kontext], [Funktionale Ziele], [Nicht-funktionale Ziele], [Bewusste Nicht-Ziele]),
)

== Motivation und Kontext

Vier Teams entwickeln das Spiel gemeinsam: Frontend, Backend, Game Logic und Story. Julian Gruber und Marcel Braunstein leiten das Projekt. Die Teams arbeiten in einem gemeinsamen Repository, und jede Änderung landet per Pull Request im Branch `main`.

Die fachliche Grundlage ist die Anforderungsliste in `functional-requirements.md`. Sie enthält #stats.requirements.total Einträge in #stats.requirements.epics Bereichen und #stats.requirements.nfr nicht-funktionale Anforderungen. Jede Anforderung hat eine stabile ID wie #req("E02-04") und eine Priorität nach MoSCoW.

#note(title: [Prioritäten])[*Must* ist für das Produkt erforderlich, *Should* wünschenswert, *Could* optional. *Won't* ist für ein späteres Release reserviert.]

== Funktionale Ziele

@tab-epics fasst die Bereiche zusammen. Die Zahlen stammen direkt aus der Anforderungsliste.

#let epics = requirements.filter(r => r.id.starts-with("E")).map(r => r.section).dedup()
#let count(sec, p) = requirements.filter(r => r.section == sec and r.priority == p).len()
#figure(
  caption: [Der Schwerpunkt liegt auf Must-Anforderungen zu KI-Eingabe, Welt, Persistenz und Frontend],
  table(
    columns: (1fr, 14mm, 14mm, 14mm, 14mm),
    align: (left, right, right, right, right),
    table.header[Bereich][Must][Should][Could][Won't],
    ..epics.map(sec => (
      sec.replace(" — ", " · "),
      str(count(sec, "Must")), str(count(sec, "Should")), str(count(sec, "Could")), str(count(sec, "Won't")),
    )).flatten()
  ),
) <tab-epics>

Drei Ziele tragen das Spielerlebnis:

+ *Natürliche Eingabe.* Das System nimmt Freitext an und bildet ihn auf genau eine Aktion ab (#req("E01-01"), #req("E01-02")).
+ *Glaubwürdige Welt.* Die Welt besteht aus Kacheln und Räumen mit Objekten, NPCs, Items, Events und Quests (#req("E02-01"), #req("E03-01")).
+ *Gemeinsames Spiel.* Mehrere Spielende teilen eine persistente Welt in Echtzeit (#req("E10-01"), #req("E10-02")).

== Nicht-funktionale Ziele

Nicht-funktionale Ziele sind prüfbar formuliert (@tab-nfr). Zahlen mit dem Zusatz „vorgeschlagen“ stimmt das Team noch mit dem Auftraggeber ab.

#figure(
  caption: [Prüfbare Qualitätsziele aus der Anforderungsliste],
  table(
    columns: (17mm, 25mm, 1fr, 14mm),
    table.header[ID][Thema][Kriterium][Prio.],
    ..reqs-in("NFR").map(r => (
      req(r.id), r.section, text(lang: "en", r.text), r.priority,
    )).flatten()
  ),
) <tab-nfr>

== Bewusste Nicht-Ziele

Manche Funktionen schließt das Projekt für die erste Version ausdrücklich aus. Sie stehen als Won't in der Anforderungsliste und erscheinen in der Roadmap (@kap-roadmap).

#for r in requirements.filter(r => r.priority == "Won't") [
  - #text(lang: "en", r.text) #req(r.id)
]

Zusätzlich gilt: Das Spiel zeigt keine dauerhaft sichtbare Karte (#req("E13-03")). Der Betrieb kommt ohne Kubernetes aus (#req("NFR-09")).

#summary(
  [Schulprojekt im SYP-Unterricht, vier Teams, eine gemeinsame Anforderungsliste.],
  [#stats.requirements.total Anforderungen, davon #stats.requirements.by_priority.at("Must") Must.],
  [Qualitätsziele sind messbar formuliert, Leistungswerte noch als Vorschlag.],
  [Survival-Werte, Währung, Shops und Karte folgen erst in späteren Releases.],
)
