# Dokumentation (Docs as Code)

Dieser Ordner enthält die technische Dokumentation als PDF-Quelle. Ein Befehl erzeugt Diagramme, Referenzen und das PDF:

```bash
make docs-setup   # einmalig: Python-Umgebung für die Generatoren
make docs         # → docs/build/answer-key-dokumentation-v<version>.pdf
                  #   und answer-key-projektvorstellung-v<version>.pdf (Kurzfassung)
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
| `make docs-clean` | löscht `build/` und `generated/` |

Für `make docs-check` muss ein LanguageTool-Server laufen, z. B. `languagetool-server --port 8081`.
Mit `--input measured=true` im Typst-Aufruf erscheinen zusätzlich die Repository-Kennzahlen im Anhang.

## Aufbau

```
docs/
  main.typ          Einstieg, bindet Kapitel ein
  overview.typ      Projektvorstellung (Kurzfassung, gleiches Template)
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

## Release

Die Dokumentation hat eine eigene SemVer-Version in `VERSION`. GitHub Actions baut das PDF nur auf Anforderung („Run workflow“) oder für einen Tag `docs-v<version>` und hängt es dann an ein eigenes Release (`.github/workflows/docs.yml`). Ein normaler Push löst keinen Build aus.
