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

Private `.env` and `.env.*` files are excluded from the frontend Docker build context; `.env.example` may contain public examples only. Keep deployment credentials in the backend environment. The repository-root `compose.yaml` serves the published combined image on port 8367; see the root README for its external PostgreSQL configuration. This does not add a frontend session interface or gameplay (`E15-03`, partial).

- Das Backend wird nur über relative Pfade aufgerufen (`fetch('/api/...')`), nie über eine feste URL.
  So funktioniert derselbe Code lokal, im Docker-Setup und später in Kubernetes.
- Alle Backend-Aufrufe liegen in `src/api/`.
