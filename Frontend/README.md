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

## Real-time proxy

The backend now exposes authenticated, metadata-only SSE at `GET /api/realtime` (`E10-02`, `E10-07`, `E13-08`, infrastructure only). Its full protocol and publication contract are in [Backend/README.md](../Backend/README.md#real-time-delivery). The frontend still only displays `/api/hello`: no session storage/UI, SSE consumer, authorized view refresh or event history is implemented. Future consumers refresh the existing bearer-authenticated `GET /api/game/view` with `Accept: application/json`; it currently returns location text only, and fresh identities get `409 PLAYER_NOT_READY` until explicitly associated with a world. Gameplay event producers and complete runtime/view integration remain backend dependencies.

The exact nginx location for `/api/realtime` forwards Authorization and the original URI over HTTP/1.1 with an empty Connection header. It disables response buffering, caching and gzip, sends `X-Accel-Buffering: no`, and uses a 75-second upstream read timeout. Default backend heartbeats arrive every 15 seconds; idle timeouts at every outer proxy must exceed the configured heartbeat (maximum 60 seconds). No WebSocket upgrade headers are used. Generic `/api/` and assets keep their existing routing. See nginx's [buffering documentation](https://nginx.org/en/docs/http/ngx_http_proxy_module.html#proxy_buffering).

Vite's existing `/api` proxy already forwards streamed responses. Future consumers should use relative `fetch` requests with explicit Authorization and `Accept: text/event-stream` headers as shown in the backend README. Native `EventSource` cannot set this bearer header. Do not put a token or player ID in the URL, select subscriptions, or treat raw response chunks as SSE messages. A future consumer must parse SSE, cancel on unmount, reconnect with backoff, and refresh the authorized view on connection/invalidations. The stream renews every 60 seconds by default, has no replay, and never extends the session lifetime. Use HTTPS outside loopback development and redact credentials in proxy logs.

`Frontend/Dockerfile` uses this template. The root published combined image serves Spring directly on port 8367, so any proxy in front of that deployment must apply equivalent streaming settings. This change does not add a frontend Compose service, broker or deployment TLS.

An optional explicit integration command requires Node 22+ and a locally available nginx binary. It fails if nginx is missing; it does not silently skip. It starts a hidden temporary nginx process and test-only HTTP/SSE upstream, runs `nginx -t`, checks immediate streaming/heartbeats, authorization and URI forwarding, 401 propagation, headers, generic API routing and client cancellation, then removes its temporary configuration/processes. No production backend/database or gameplay fixture is shipped.

```bash
NGINX_BINARY=/absolute/path/to/nginx npm run test:proxy
npm run lint
npm run build
```

PowerShell:

```powershell
$env:NGINX_BINARY = 'C:/tools/nginx/nginx.exe'
npm run test:proxy
npm run lint
npm run build
```

The proxy test is separate from the default lint/build and CI, which currently has no nginx binary setup. It does not verify the complete container deployment or the browser UI.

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
