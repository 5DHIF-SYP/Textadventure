#import "../template/brand.typ": *
#import "../template/layout.typ": meta
#import "../template/components.typ": *
#import "../template/data.typ": *

= Qualitätssicherung <kap-quality>

#intro(
  audience: ("Entwickler", "Bewerter"),
  lead: [Korrektheit wird auf vier Ebenen nachgewiesen: Regeln in Unit-Tests, Datenbank und Import in Integrationstests, die KI über eine eigene Testmenge und das ganze Spiel durch automatisches Durchspielen. Zeit und Zufall sind in Tests austauschbar.],
  topics: ([Teststrategie], [Walkthrough-Tests], [Werkzeuge und statische Analyse], [Qualitätsziele], [Bekannte Abweichungen]),
)

== Teststrategie

Die Teststrategie legt Ebenen, Zuständigkeiten und Werkzeuge fest (#req("E17-01"), @tab-test-levels). Jede neue Funktion und jeder Fehlerfix bringt eigene Tests mit: Erfolgsfall, ungültige Eingabe, Randfall und, wo nötig, Persistenz.

#figure(
  caption: [Vier Testebenen decken Regeln, Daten, KI und das ganze Spiel ab],
  table(
    columns: (30mm, 1fr, 36mm),
    table.header[Ebene][Prüft][Anforderungen],
    [Unit], [Bewegung, Schlüssel, Gewicht, Kombinationen, Quests, Events, Parser und Zeitskala], [#req("E17-03"), #req("E07-04")],
    [Integration], [PostgreSQL-Zugriff, Idempotenz des YAML-Imports, Persistenz über Neustarts], [#req("E11-04"), #req("E12-05")],
    [KI-Testmenge], [Eingabesätze gegen erwartete Aktionen; misst die Trefferquote. Der Interpreter selbst wird mit einer simulierten KI getestet.], [#req("E17-02")],
    [Ende-zu-Ende], [Mehrere gleichzeitige Clients und Wiederanlauf nach Container-Stopp], [#req("E17-04")],
  ),
) <tab-test-levels>

== Walkthrough-Tests

Ein Walkthrough-Test spielt eine Questline vollständig und automatisch durch. Er sendet die Befehle der Lösung aus Anhang @app-walkthrough nacheinander an die API und prüft nach jedem Schritt den erwarteten Zustand.

#tip[Walkthrough-Tests nutzen eine injizierte Uhr und einen festen Zufalls-Seed. Damit laufen zeitabhängige Events und zufällige Ereignisse bei jedem Lauf gleich ab (#req("NFR-11")).]

== Werkzeuge und statische Analyse

#table(
  columns: (36mm, 1fr),
  table.header[Werkzeug][Einsatz],
  [JUnit 5, Spring Boot Test], [Unit- und Slice-Tests im Backend; `MockMvc` prüft REST-Endpunkte.],
  [Testcontainers], [PostgreSQL-Integrationstests gegen eine echte Datenbank.],
  [`java.time.Clock`, Seed], [Austauschbare Zeit- und Zufallsquelle (#req("E08-09"), #req("E07-04")).],
  [oxlint, `tsc`], [Lint und Typprüfung des Frontends bei jedem Build.],
  [GitHub Actions], [Führt Backend- und Frontend-Tests sowie Lint und Build des Frontends für jede Änderung an `main` aus.],
  [Code-Review], [Jeder Pull Request wird von einer zweiten Person geprüft (#req("E17-05")).],
)

Ein bestehender Test zeigt das Muster für Slice-Tests (@lst-test).

#listing("Backend/src/test/java/at/htl/textadventure/api/HelloControllerTest.java", from: "@WebMvcTest", to: "isNotEmpty", after: 2, caption: [Ein Slice-Test prüft einen REST-Endpunkt ohne den ganzen Server]) <lst-test>

== Aktueller Teststand

@tab-tests wird bei jedem Build aus dem Repository gezählt. Integrationstests starten mit Testcontainers eine echte PostgreSQL-Datenbank; dafür muss Docker laufen.

#figure(
  caption: [Automatisierte Tests im Repository, generiert],
  table(
    columns: (1fr, 34mm),
    align: (left, right),
    table.header[Kennzahl][Wert],
    [Testklassen im Backend], [#test-stats.backend_classes],
    [Testmethoden im Backend (JUnit 5)], [#test-stats.backend_methods],
    [davon Klassen mit PostgreSQL über Testcontainers], [#test-stats.backend_testcontainers.len()],
    [Testdateien im Frontend (Vitest)], [#test-stats.frontend_files],
    [Test-Skripte im Frontend], [#test-stats.frontend_scripts.map(raw).join(", ")],
  ),
) <tab-tests>

Das Backend testet mit `./mvnw -B verify`, das Frontend mit `npm test`.

== Qualitätsziele

Die Ziele stammen aus den nicht-funktionalen Anforderungen. Zu jedem Ziel legt @tab-quality-targets fest, wie es geprüft wird. Stand: #meta.date.

#figure(
  caption: [Qualitätsziele mit Zielwert und Messmethode],
  table(
    columns: (30mm, 30mm, 1fr),
    table.header[Ziel][Zielwert][Messmethode],
    [Antwortzeit Game Logic], [< 200 ms], [Zeitmessung je Befehl im Integrationstest],
    [Antwortzeit inkl. KI], [95 % < 5 s], [Perzentil über die KI-Testmenge],
    [Sichtbarkeit für andere], [< 1 s], [Zwei Clients im selben Raum],
    [Gleichzeitige Spieler], [≥ 20], [Lasttest mit parallelen Sitzungen],
    [Wiederanlauf], [< 60 s], [Container stoppen und Zeit bis Health „UP“ messen],
    [Prompt-Injection], [0 unerlaubte Aktionen], [Angriffssätze in der KI-Testmenge],
  ),
) <tab-quality-targets>

== Bekannte Abweichungen

Zwei Stellen weichen zwischen Story und Anforderungen voneinander ab. Das Team klärt sie vor der Umsetzung des jeweiligen Bereichs.

#table(
  columns: (32mm, 1fr, 1fr),
  table.header[Thema][Abweichung][Umgang],
  [NPC-Zeitpläne], [Umfangreiche Zeitpläne stehen als Could (#req("E06-07")) und als Won't (#req("E18-07")).], [Einfache Zeitpläne nach #req("E06-06"); der Umfang wird mit dem Team geklärt.],
  [Währung], [Die Questline nutzt Sticker und Rosies Shop; beides ist Won't für die erste Version.], [Siehe Risiko R5 in @kap-roadmap.],
)

#summary(
  [Vier Testebenen: Unit, Integration, KI-Testmenge, Ende-zu-Ende.],
  [Walkthrough-Tests spielen Questlines automatisch und reproduzierbar durch.],
  [Uhr und Zufall sind injizierbar; Tests laufen deterministisch.],
  [Qualitätsziele haben einen Zielwert und eine Messmethode.],
)
