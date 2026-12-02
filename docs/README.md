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
| `make docs` | `build/answer-key-dokumentation-v<version>.pdf` |
| `make docs-check` | prüft Verweise, Rechtschreibung (de-AT), Links, Schriften, Tags und Dateigröße |
| `make docs-preview` | alle Seiten als PNG in `build/preview/` |
| `make overview` | `projektvorstellung/answer-key-projektvorstellung-v<version>.pdf` |
| `make docs-clean` | löscht `build/` und `generated/` |

Für `make docs-check` muss ein LanguageTool-Server laufen, zum Beispiel mit `languagetool-server --port 8081`.

## Aufbau

```
docs/
  main.typ              Einstieg der technischen Dokumentation
  VERSION               Version der Dokumentation
  status.yaml           Umsetzungsstand je Anforderungsbereich (von Hand gepflegt)
  chapters/             Titelei, Kapitel 0 bis 9, Anhang
  template/             Farben, Schriften, Layout, Komponenten, Titelseite
  diagrams/             Diagramme (D2 und Typst)
  adr/                  Architekturentscheidungen, 0000 ist die Vorlage
  assets/fonts/         Inter und JetBrains Mono (SIL OFL)
  tools/                Build, Prüfungen, Generatoren, Wortliste
  projektvorstellung/   Projektvorstellung: Quelle und PDF
  examples/             Beispiel-PDF der technischen Dokumentation
  generated/            Ausgabe der Generatoren, nicht versioniert
  build/                PDF, SVGs und Vorschau, nicht versioniert
```

## Generierte Inhalte

Was sich mit dem Code ändert, wird nicht abgeschrieben, sondern bei jedem `make docs` neu erzeugt. `tools/generate.py` liest dazu Code, Konfiguration und Inhalte und schreibt die Ergebnisse nach `generated/`:

| Inhalt | Quelle |
|---|---|
| Container, Ports, Volumes, Healthchecks | `compose.yaml`, `Backend/docker-compose.yml` |
| Konfiguration | `application.properties`, Compose-Dateien, `Backend/.env.example`, `world.yaml` |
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

## Build-Auslöser

Die PDFs werden lokal gebaut. Commits, Pushes, Pull Requests und Merges lösen keinen Build aus.

| Aufgabe | Auslöser |
|---|---|
| Dokumentation bauen | `make docs` |
| Dokumentation prüfen | `make docs-check` |
| Projektvorstellung bauen | `make overview` |
| Workflow „Documentation PDF“ | manuell im Actions-Tab |
| Release mit PDF | Workflow auf einem Tag `docs-v<version>` starten |

Der Workflow `.github/workflows/docs.yml` installiert Typst, D2, Python und poppler, führt `tools/build.sh` und `tools/check.sh` aus, prüft die Links und stellt das PDF als Artefakt bereit. Auf einem Tag, der zu `VERSION` passt, legt er zusätzlich ein Release an.

Die Projektvorstellung enthält eigens gestaltete Grafiken und wird deshalb nur mit `make overview` gebaut, nicht im Workflow.

`.github/workflows/release.yml` gehört nicht zur Dokumentation. Er läuft bei Pushes und Pull Requests auf `main`.

## Release

Die Dokumentation hat eine eigene Versionsnummer nach SemVer in `VERSION`, unabhängig von der Anwendung. Ablauf:

1. `VERSION` erhöhen und die Versionshistorie in `chapters/front.typ` ergänzen.
2. Committen und pushen.
3. Tag `docs-v<version>` setzen und pushen.
4. Den Workflow im Actions-Tab auf diesem Tag starten.
