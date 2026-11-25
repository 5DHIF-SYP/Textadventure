# Textadventure Frontend

Text-Oberfläche für das Textadventure.
React + TypeScript, gebaut mit Vite.

## Voraussetzungen

- Node.js 22 oder neuer

## Starten

```bash
npm ci
npm run dev
```

Das Frontend läuft dann auf http://localhost:5173.

Alle Aufrufe auf `/api/...` leitet der Vite-Dev-Server an das Backend auf http://localhost:8080 weiter
(siehe `vite.config.ts`). Die lokale Demo mit vorbereiteten Ansichten startet unter
`http://localhost:5173/?mock=1`. Der Produktionsbuild ruft das Backend auf.

## Befehls-API

- `POST /api/commands` sendet den Freitext als JSON, z. B. `{"text":"go north"}` (`E01-01`, `E13-01`).
  Der aktuelle Backend-Branch liefert bei ungültigen Anfragen HTTP 400 mit `{message}` und bei
  gültigen Anfragen HTTP 501 mit `{message}`, solange der Game-Engine-Anschluss fehlt.
- Der Client unterstützt für den späteren Spielbetrieb die vorgeschlagenen Antwortformen
  `{status:"ok", message, view}` und `{status:"rejected", code, message}`. Die dazu passende
  Spielansicht wird über den vorgeschlagenen Endpunkt `GET /api/game/view` geladen. Die
  endgültigen Spiel-DTOs und die Implementierung der Spielansicht stehen noch aus.
- Bei HTTP 404 oder 501 für die Spielansicht bleibt die Texteingabe verfügbar und der
  Verlauf zeigt, dass die Spielwelt fehlt. Bei anderen Startfehlern bietet die
  Oberfläche einen erneuten Leseversuch an.
- Die Konsole akzeptiert nichtleeren Freitext bis zum aktuellen API-Limit von 1000
  UTF-16-Codeeinheiten. Sie zeigt verständliche Meldungen für abgelehnte Anfragen
  (`NFR-06`, `NFR-10`). Bei einem unklaren Befehlsresultat lädt der Client die
  Spielansicht neu. Eine erneute Befehlsanfrage löst der Spieler selbst aus.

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
