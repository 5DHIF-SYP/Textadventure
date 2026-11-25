# Dokumentation (Docs as Code)

Dieser Ordner enthält die technische Dokumentation als PDF-Quelle. Ein Befehl erzeugt Diagramme, Referenzen und das PDF:

```bash
make docs-setup   # einmalig: Python-Umgebung für die Generatoren
make docs         # → docs/build/answer-key-dokumentation-v<version>.pdf
```

## Voraussetzungen

| Werkzeug | Version | Zweck |
|---|---|---|
| [Typst](https://typst.app) | 0.15.1 | Satz des PDFs |
| [D2](https://d2lang.com) | 0.9.0 | Diagramme als Code |
| Python | ≥ 3.12 | Generatoren (PyYAML, PyMuPDF) |
| poppler | aktuell | `pdfinfo`, `pdffonts`, Vorschaubilder |
| LanguageTool, lychee | aktuell | nur für `make docs-check` |

macOS: `brew install typst d2 poppler languagetool lychee`

## Befehle

| Befehl | Wirkung |
|---|---|
| `make docs` | Generatoren, Diagramme und PDF (Akzentfarbe Phosphor) |
| `make docs-amber` | dasselbe mit der Akzentfarbe Bernstein |
| `make docs-check` | Verweise, Rechtschreibung (de-AT), Links, Schriften, Tags, Dateigröße |
| `make docs-preview` | alle Seiten als PNG nach `docs/build/preview/` |
| `make overview` | Projektvorstellung nach `docs/projektvorstellung/answer-key-projektvorstellung-v<version>.pdf` |
| `make docs-clean` | löscht `build/` und `generated/` |

Für `make docs-check` muss ein LanguageTool-Server laufen, z. B. `languagetool-server --port 8081`.
Mit `--input measured=true` im Typst-Aufruf erscheinen zusätzlich die Repository-Kennzahlen im Anhang.

## Aufbau

```
docs/
  main.typ          Einstieg, bindet Kapitel ein
  projektvorstellung/  Projektvorstellung: Quelle und fertiges PDF (von Hand, nur mit make overview)
  examples/         Beispiel-PDF der Dokumentation (fester Stand, nicht automatisch aktualisiert)
  VERSION           Doku-Version (unabhängig von der Anwendung)
  template/         Brand-Tokens, Layout, Komponenten, Titelseite, ADR-Renderer
  chapters/         front, 00-summary … 09-roadmap, appendix
  diagrams/         D2-Quellen (+ build-pipeline.typ)
  adr/              Architekturentscheidungen als Markdown (0000 = Vorlage)
  assets/fonts/     Inter und JetBrains Mono (SIL OFL)
  tools/            build.sh, check.sh, Generatoren, Wortliste
  generated/        Ausgabe der Generatoren (nicht versioniert)
  build/            PDF, SVGs, Vorschau (nicht versioniert)
```

## Was generiert wird

`tools/generate.py` liest Code und Content und schreibt nach `generated/`:

- Kennzahlen (Anforderungen, Aktionstypen, Figuren, Content-Dateien)
- Befehlsreferenz aus `Story/content-yaml/actions.yaml`
- Konfigurationstabelle aus `application.properties`, Compose-Dateien, Dockerfiles und `world.yaml`
- Versionstabelle aus `pom.xml`, `package.json`, Workflow und Dockerfiles
- Weltkarte und Entity-Diagramme aus den Content-Dateien

Code-Ausschnitte bindet das Template direkt aus den Quelldateien ein, mit Datei- und Zeilenangabe.

## Was automatisch passiert und was nicht

**Automatisch passiert nichts.** Ein Commit, Push, Pull Request oder Merge baut kein PDF und startet keinen Workflow dieser Dokumentation. Es gibt keine Git-Hooks.

| Was | Wann | Wie |
|---|---|---|
| Dokumentation bauen | nur auf Befehl | `make docs` lokal |
| Dokumentation prüfen | nur auf Befehl | `make docs-check` lokal (braucht LanguageTool) |
| Projektvorstellung bauen | nur auf Befehl | `make overview` lokal; nie in der CI |
| Workflow auf GitHub | nur auf Knopfdruck | Actions → „Documentation PDF“ → „Run workflow“ |
| Release mit PDF | nur auf Knopfdruck | den Workflow auf einem Tag `docs-v<version>` starten |
| Version erhöhen, Tag setzen, pushen | immer von Hand | `docs/VERSION` ändern, Tag anlegen, pushen |

Der Workflow (`.github/workflows/docs.yml`) installiert Typst, D2, Python und poppler, führt `docs/tools/build.sh` und `docs/tools/check.sh` aus, prüft die Links mit lychee und stellt das PDF als Download bereit. Wird er auf einem Tag `docs-v<version>` gestartet, der zu `docs/VERSION` passt, legt er zusätzlich ein Release „Dokumentation v<version>“ an.

Die Projektvorstellung (`projektvorstellung/`) enthält Grafiken, die von Hand gestaltet sind. Sie wird deshalb nie automatisch gebaut. Ändern sich Inhalte, wird sie bewusst überarbeitet und mit `make overview` neu erzeugt.

Unabhängig davon läuft der Workflow des Teams `.github/workflows/release.yml` bei jedem Push und Pull Request auf `main` automatisch und legt bei einem Push auf `main` ein App-Release an. Er gehört nicht zur Dokumentation.

## Release

Die Dokumentation hat eine eigene SemVer-Version in `VERSION`. Für ein Release `docs/VERSION` erhöhen, committen, einen Tag `docs-v<version>` setzen und pushen und danach den Workflow auf diesem Tag von Hand starten.
