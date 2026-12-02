#import "../template/brand.typ": *
#import "../template/layout.typ": meta
#import "../template/components.typ": *

= Dokumentinformation <docinfo>

Dieses Dokument ist das Referenzwerk zu #emph(project.name). Es beschreibt das Spielkonzept, die Zielarchitektur und den Betrieb des Systems. Die README im Repository bleibt der schnelle Einstieg und verweist hierher. Die Kapitel beschreiben die Zielarchitektur. Wie weit sie umgesetzt ist, zeigen die Zeile „Umsetzungsstand“ am Anfang der Kapitel und die Übersicht in @app-status.

#table(
  columns: (34mm, 1fr),
  table.header[Merkmal][Wert],
  [Titel], [#project.name – #project.subtitle],
  [Untertitel], [#project.scope],
  [Version], [v#meta.version],
  [Build-Datum], [#meta.date],
  [Git-Commit], [#raw(meta.commit)],
  [Herausgeber], [#project.authors.join(", ")],
  [Projektleitung], [#project.leads.join(", ")],
  [Teams], [#project.teams.join(", ")],
  [Sprache], [Deutsch (Österreich); Spieltexte auf Englisch],
  [Repository], [#link(project.repo)[#project.repo.replace("https://", "")]],
)

== Versionen

Die Dokumentation trägt die Version der Anwendung. Zu jedem Release auf GitHub gehört das passende PDF; ältere Fassungen hängen an den früheren Releases. Ein Build zwischen zwei Releases trägt den Zusatz „-dev“.

== Konventionen

Code-Bezeichner, Befehle und Dateinamen stehen in `Monospace`. Spieltexte erscheinen nur in Transkript-Blöcken. Anforderungen werden mit ihrer ID zitiert, zum Beispiel #req("E02-04"). Vier Boxtypen ordnen Zusatzinformationen ein:

#grid(
  columns: (1fr, 1fr), column-gutter: g(2),
  note[Ergänzender Sachverhalt.],
  tip[Praktische Abkürzung im Alltag.],
  warning[Stelle mit Fehlerrisiko.],
  decision[Tragende Architekturentscheidung.],
)
