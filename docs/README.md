# Dokumentation

Dieser Ordner enthält die Quellen der technischen Dokumentation und der Projektvorstellung. Beide werden mit [Typst](https://typst.app) gesetzt; die Diagramme entstehen mit [D2](https://d2lang.com) oder direkt in Typst.

## Voraussetzungen

| Werkzeug | Version | Zweck |
|---|---|---|
| Typst | 0.15.1 | Satz der PDFs |
| D2 | 0.9.0 | Diagramme |
| Python | 3.12 oder neuer | Generatoren (PyYAML, PyMuPDF) |
| poppler | aktuell | `pdfinfo`, `pdffonts`, Vorschaubilder |
| LanguageTool, lychee | aktuell | nur für `make docs-check` |

Installation unter macOS:

```bash
brew install typst d2 poppler languagetool lychee
make docs-setup
```

## Befehle

| Befehl | Ergebnis |
|---|---|
| `make docs` | `build/answer-key-dokumentation.pdf` |
| `make docs-check` | prüft Verweise, Rechtschreibung (de-AT), Links, Schriften, Tags und Dateigröße |
| `make docs-preview` | alle Seiten als PNG in `build/preview/` |
| `make docs-example` | baut das PDF und kopiert es nach `examples/answer-key-dokumentation.pdf` |
| `make overview` | `projektvorstellung/answer-key-projektvorstellung-v<version>.pdf` |
| `make docs-clean` | löscht `build/` und `generated/` |

Für `make docs-check` muss ein LanguageTool-Server laufen, zum Beispiel mit `languagetool-server --port 8081`.

## Aufbau

```
docs/
  main.typ              Einstieg der technischen Dokumentation
  status.yaml           Umsetzungsstand je Anforderungsbereich (von Hand gepflegt)
  chapters/             Titelei, Kapitel 0 bis 8, Anhang
  template/             Farben, Schriften, Layout, Komponenten, Titelseite
  diagrams/             Diagramme (D2 und Typst)
  assets/fonts/         Inter und JetBrains Mono (SIL OFL)
  tools/                Build, Prüfungen, Generatoren, Wortliste
  projektvorstellung/   Projektvorstellung: Quelle und PDF
  examples/             Beispiel-PDF der Dokumentation
  generated/            Ausgabe der Generatoren, nicht versioniert
  build/                PDF, SVGs und Vorschau, nicht versioniert
```

## Generierte Inhalte

Was sich mit dem Code ändert, wird nicht abgeschrieben, sondern bei jedem `make docs` neu erzeugt. `tools/generate.py` liest dazu Code, Konfiguration und Inhalte und schreibt die Ergebnisse nach `generated/`:

| Inhalt | Quelle |
|---|---|
| Kubernetes-Komponenten, Prüfungen, Updates | `k8s/textadventure.yaml` |
| Container, Ports, Volumes, Healthchecks | `compose.yaml` |
| Konfiguration | `application.properties`, `compose.yaml`, `Backend/.env.example`, `world.yaml` |
| Versionen | `pom.xml`, `package.json`, Workflow, Dockerfiles |
| Backend-Pakete und Abhängigkeiten | Verzeichnisse und Imports unter `Backend/src/main/java` |
| HTTP-Endpunkte | Controller im Paket `api` |
| Vom Parser erkannte Formulierungen | `command/CommandParser.java` |
| Datenbank-Schema und ER-Diagramm | Flyway-Migrationen `db/migration/V*.sql` |
| Teststand | Testklassen im Backend, Testdateien im Frontend |
| Build-Pipeline und Images | `.github/workflows/release.yml`, Git-Tags |
| Befehlsreferenz, Kennzahlen, Weltkarte, Entity-Diagramme | `Story/content-yaml/`, `functional-requirements.md` |

Code-Ausschnitte werden direkt aus den Quelldateien eingebunden. Sie werden über Suchtexte statt fester Zeilennummern ausgewählt und folgen so Änderungen an der Quelle.

## Umsetzungsstand

Die Kapitel beschreiben die Zielarchitektur. Wie weit sie umgesetzt ist, steht in `status.yaml`: je Anforderungsbereich ein Status (`done`, `partial`, `planned`), Belegdateien und ein Satz zum Stand. Daraus entstehen die Zeile „Umsetzungsstand“ am Anfang der Kapitel und die Übersicht im Anhang.

Die Datei wird im selben Pull Request angepasst wie die Änderung, die einen Bereich weiterbringt. `make docs` bricht ab, wenn eine Belegdatei nicht mehr existiert.

## Wo liegt das PDF?

Zu jedem Release der Anwendung gehört das passende PDF. Der Workflow `.github/workflows/docs.yml` startet, sobald „Build & Release“ nach einem Push auf `main` ein Release angelegt hat. Er baut das PDF, prüft Verweise, Rechtschreibung und Links und hängt es als `answer-key-dokumentation.pdf` an dieses Release.

Die neueste Fassung liegt immer unter [github.com/5DHIF-SYP/Textadventure/releases/latest/download/answer-key-dokumentation.pdf](https://github.com/5DHIF-SYP/Textadventure/releases/latest/download/answer-key-dokumentation.pdf).

| Aufgabe | Auslöser |
|---|---|
| PDF am Release | automatisch nach jedem Release der Anwendung |
| PDF erneut anhängen | Workflow „Documentation PDF“ im Actions-Tab mit dem Tag, etwa `v0.1.22` |
| Probelauf eines Branches | Workflow im Actions-Tab ohne Tag; das PDF liegt dann als Artefakt am Lauf |
| Lokal bauen und prüfen | `make docs`, `make docs-check` |
| Beispiel im Repository | `make docs-example`, danach committen |
| Projektvorstellung | `make overview`, danach committen |

Ein Fehler im Doku-Workflow hält die Images nicht auf; `release.yml` bleibt davon unberührt.

Dazu liegt ein Beispiel in [`examples/`](examples/). Es zeigt das Ergebnis ohne eigenen Build, wird aber nur von Hand aktualisiert.

## Version

Die Dokumentation trägt die Version der Anwendung. `tools/build.sh` liest sie aus dem Git-Tag des Commits, etwa `0.1.22`. Liegt kein Release-Tag auf dem Commit, erscheint der letzte Tag mit dem Zusatz `-dev`. Mit `DOCS_VERSION` lässt sich die Version vorgeben.

Die Projektvorstellung enthält eigens gestaltete Grafiken und wird deshalb nur mit `make overview` gebaut und committet; sie behält ihre eigene Version.
