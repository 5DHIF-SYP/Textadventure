# Dokumentation

Dieser Ordner enthält die technische Dokumentation als Webseite. Sie wird mit [Astro](https://astro.build) und [Starlight](https://starlight.astro.build) gebaut, die Diagramme entstehen mit [D2](https://d2lang.com). Im Betrieb läuft sie als eigenes Image `ghcr.io/5dhif-syp/textadventure/docs` auf Port **8368**.

## Voraussetzungen

| Werkzeug | Version | Zweck |
|---|---|---|
| Node.js | 22 oder neuer | Astro und Starlight |
| Python | 3.12 oder neuer | Generatoren (PyYAML) |
| D2 | 0.9.0 | Diagramme |
| Docker | aktuell | nur für `make docs-image` |

Installation unter macOS:

```bash
brew install node d2
make docs-setup
```

## Befehle

Alle Befehle werden im Wurzelverzeichnis des Repositorys ausgeführt.

| Befehl | Ergebnis |
|---|---|
| `make docs-setup` | legt einmalig die Python-Umgebung an und installiert die Node-Pakete |
| `make docs-dev` | Entwicklungsserver mit Live-Reload unter `http://localhost:4321` |
| `make docs` | baut die Webseite nach `dist/` und prüft alle internen Links |
| `make docs-preview` | baut die Webseite und liefert das Ergebnis lokal aus |
| `make docs-image` | baut dasselbe Image wie die Pipeline und startet es unter `http://localhost:8368` |
| `make docs-clean` | löscht `dist/`, `generated/`, `public/diagrams/` und `.astro/` |

## Aufbau

```
docs/
  project.json          Projektname, der auf allen Seiten erscheint
  status.yaml           Umsetzungsstand je Anforderungsbereich, von Hand gepflegt
  astro.config.mjs      Seitenstruktur, Theme und Erweiterungen
  src/content/docs/     Seiten als MDX, ein Ordner je Bereich der Navigation
  src/components/       wiederverwendbare Bausteine (Tabellen, Diagramme, Hinweise)
  src/overrides/        angepasste Starlight-Komponenten, zum Beispiel die Startseite
  src/styles/           Farben und Schriften
  diagrams/             handgezeichnete D2-Diagramme
  adr/                  Architekturentscheidungen als Markdown, 0000 ist die Vorlage
  assets/fonts/         Inter für die Diagramme (SIL OFL)
  tools/                Generator, Diagramm-Renderer und D2-Theme
  generated/            Ausgabe des Generators, nicht versioniert
  public/diagrams/      gerenderte Diagramme (hell und dunkel), nicht versioniert
  dist/                 fertige Webseite, nicht versioniert
```

## Generierte Inhalte

Vor jedem Build liest `tools/generate.py` Code und Inhalte des Repositorys und schreibt die Ergebnisse nach `generated/`. Daraus entstehen unter anderem:

- Kennzahlen zu Anforderungen, Aktionstypen, Figuren und Content-Dateien
- die Befehlsreferenz aus `Story/content-yaml/actions.yaml`
- die Konfigurationstabelle aus `application.properties`, Compose-Dateien, Dockerfiles und `world.yaml`
- die Versionstabelle aus `pom.xml`, den `package.json`-Dateien, den Workflows und Dockerfiles
- REST-Endpunkte, Schnittstellen, Pakete und das Datenbankschema aus dem Backend-Code
- die Komponenten aus `compose.yaml` und `k8s/textadventure.yaml` sowie die Jobs der Workflows
- Weltkarte und Entity-Diagramme aus den Content-Dateien

`tools/render_diagrams.py` rendert danach alle Diagramme in einer hellen und einer dunklen Variante nach `public/diagrams/`. Code-Ausschnitte werden direkt aus den Quelldateien eingebunden. Ändert sich der Code, ändert sich die Dokumentation beim nächsten Build mit.

## Veröffentlichung

Der Workflow `.github/workflows/docs.yml` baut die Dokumentation mit `Docker/docs.Dockerfile`:

| Auslöser | Ergebnis |
|---|---|
| Pull Request auf `main` | Build mit Linkprüfung, nichts wird veröffentlicht |
| erfolgreicher Lauf von „Build & Release“ auf `main` | Image mit Versionsnummer, `sha-<commit>` und `latest` in ghcr.io |
| manueller Start auf `main` | wie nach einem Release |

Die Dokumentation trägt dieselbe Versionsnummer wie Backend und Frontend. Im Cluster aktualisiert Keel den Deployment `docs` innerhalb einer Minute; Einrichtung und Smoke-Test beschreibt [`k8s/README.md`](../k8s/README.md).

Wie man Seiten schreibt und welche Bausteine es gibt, steht in der Dokumentation selbst auf den Seiten „Dokumentation pflegen“ und „Bausteine“.
