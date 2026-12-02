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

== Versionshistorie

Die Dokumentation trägt eine eigene Versionsnummer nach SemVer. Sie ist unabhängig von den Versionen der Anwendung.

#table(
  columns: (18mm, 24mm, 1fr),
  table.header[Version][Datum][Änderung],
  [v1.0.0], [#meta.date], [Erste vollständige Fassung: Spielkonzept, Zielarchitektur, Betrieb und Qualität.],
)

== Lesewege

Jedes Kapitel ist einzeln lesbar. Die Tabelle zeigt, welche Kapitel für welche Leserschaft zuerst wichtig sind.

#table(
  columns: (42mm, 1fr),
  table.header[Leserschaft][Empfohlene Kapitel],
  [Entscheider und Bewerter], [@kap-summary, @kap-intro, @kap-game],
  [Entwickler], [@kap-arch, @kap-engine, @kap-data, @kap-adr],
  [Content-Autoren], [@kap-game, @kap-data, Anhang @app-commands],
  [Betrieb und DevOps], [@kap-infra, @kap-quality],
)

== Konventionen

Code-Bezeichner, Befehle und Dateinamen stehen in `Monospace`. Spieltexte erscheinen nur in Transkript-Blöcken. Anforderungen werden mit ihrer ID zitiert, zum Beispiel #req("E02-04"). Vier Boxtypen ordnen Zusatzinformationen ein:

#grid(
  columns: (1fr, 1fr), column-gutter: g(2),
  note[Ergänzender Sachverhalt.],
  tip[Praktische Abkürzung im Alltag.],
  warning[Stelle mit Fehlerrisiko.],
  decision(adr: "Kap. 8")[Verweis auf eine Architekturentscheidung.],
)
