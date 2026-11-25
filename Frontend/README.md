# Textadventure Frontend

Text-Oberfläche für das Textadventure.
React + TypeScript, gebaut mit Vite.

## Voraussetzungen

- Node.js 22 oder neuer

## Starten

```bash
npm install
npm run dev
```

Das Frontend läuft dann auf http://localhost:5173.

Alle Aufrufe auf `/api/...` leitet der Vite-Dev-Server an das Backend auf http://localhost:8080 weiter
(siehe `vite.config.ts`). Läuft das Backend, zeigt die Startseite die Antwort von `/api/hello`.

## Lint und Build

```bash
npm run lint    # Code prüfen (oxlint)
npm run build   # Typprüfung + Produktions-Build nach dist/
```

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

## Englische Texte (E13-02)

Die erste Version verwendet englische Texte. Frontend-eigene Beschriftungen, Statusmeldungen und die Formatierung der Spielzeit werden in `src/content/en.ts` gepflegt und ?ber `src/components/uiText.ts` eingebunden. Der Titel in `index.html` ist der statische Browsertitel. Die Ortsbeschreibungen und Befehlsantworten im Spiel stammen aus der Spielansicht bzw. dem API-Ergebnis.

Mit `npm run dev` und `http://localhost:5173/?mock=1` lassen sich Beschriftungen, Richtungen und Spielzeit lokal pr?fen.

Die lokale Demo bezieht englische Ortsbeschreibungen aus `src/mocks/views.json` und Befehlsantworten aus `src/mocks/messages.en.json`. In der Vorschau zeigen etwa `look`, `go north` und `go east` die Ausgabe f?r einen g?ltigen Befehl, eine Bewegung und einen blockierten Weg.
