# Textadventure Frontend

Text-Oberfläche für das Textadventure.
React + TypeScript, gebaut mit Vite.

## Voraussetzungen

- Node.js 22.12 oder neuer (Node.js 22 LTS oder aktuelle LTS-Version)

## Starten

```bash
npm ci
npm run dev
```

Das Frontend läuft dann auf http://localhost:5173.

Alle Aufrufe auf `/api/...` leitet der Vite-Dev-Server an das Backend auf http://localhost:8080 weiter
(siehe `vite.config.ts`). Läuft das Backend, zeigt die Startseite die Antwort von `/api/hello`.

## Tests, Lint und Build

```bash
npm test        # Frontend-Tests mit Vitest
npm run lint    # Code prüfen (oxlint)
npm run build   # Typprüfung + Produktions-Build nach dist/
```

Die Tests für die lokale Demo prüfen die Befehlsannahme, die Standortanzeige nach einer Bewegung, abgelehnte und abgebrochene Befehle sowie die Rückkehr zum Demo-Standort in derselben Browser-Sitzung. Sie laufen ohne Backend.

Tests liegen in `tests/`. Vitest verwendet standardmäßig Node. Für Komponenten-Tests mit React Testing Library setzt die Testdatei `// @vitest-environment jsdom`. Der Build prüft auch die Typen der Testdateien.

## Aufbau

```
src/
├── main.tsx        Einstiegspunkt
├── App.tsx         Startseite
├── index.css       Globale Styles
└── api/client.ts   Alle Aufrufe ans Backend
```

## Konventionen

- Das Backend wird nur über relative Pfade aufgerufen (`fetch('/api/...')`), nie über eine feste URL.
  So funktioniert derselbe Code lokal, im Docker-Setup und später in Kubernetes.
- Alle Backend-Aufrufe liegen in `src/api/`.

## Hilfe im Spiel

`help` zeigt im Verlauf eine kurze Anleitung zur Eingabe, zu `look` und zur Bewegung. Bei Verbindung zum Backend ergänzt `GET /api/help` die Anleitung mit dem Hilfetext des Servers. Schlägt der Abruf fehl, bleibt die Kurzanleitung verfügbar. Im lokalen Demo-Modus (`/?mock=1`) beschreibt `help` die verfügbaren Demo-Befehle.

## Befehlsverarbeitung

Während der Client auf die Befehlsantwort wartet, zeigt die Konsole `Processing command…` und sperrt die Eingabe vorübergehend. Der Status bleibt auch bei einer längeren serverseitigen KI-Verarbeitung aktiv. Die Oberfläche zeigt den Zustand der gesamten Anfrage an. Wenn reduzierte Bewegung im Betriebssystem eingestellt ist, bleibt das Wartesymbol statisch.
