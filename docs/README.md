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

`tools/generate.py` liest Code und Inhalte und schreibt die Ergebnisse nach `generated/`:

- Kennzahlen zu Anforderungen, Aktionstypen, Figuren und Content-Dateien
- Befehlsreferenz aus `Story/content-yaml/actions.yaml`
- Konfigurationstabelle aus `application.properties`, Compose-Dateien, Dockerfiles und `world.yaml`
- Versionstabelle aus `pom.xml`, `package.json`, Workflow und Dockerfiles
- Weltkarte und Entity-Diagramme aus den Content-Dateien

Code-Ausschnitte werden direkt aus den Quelldateien eingebunden, mit Datei- und Zeilenangabe.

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
