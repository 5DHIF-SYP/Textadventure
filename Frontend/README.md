# Textadventure Frontend

React/TypeScript text console. Node.js 22.12+ is required.

The local English guide includes `pet <animal>`, `interact with <object>`,
`take <amount> <item>`, `buy <amount> <item> from <character>` and
`exchange <amount> <item> for <currency> with <character>`, as well as
`open <object>`, `give <item> to <character>`
and `answer <number> to <character>` for numbered dialogue choices
and the backend's authored object/quest rules. Gift, reward and event messages use
the existing command history; weekday NPC/world changes use existing view invalidations.
Shop offers and tax-inclusive prices appear in backend-provided possible interactions.
Coins/stickers remain ordinary inventory entries; all prices, tax, exchange rates,
dialogue requirements, hint counters and quest progress belong to the backend.
Scheduled announcements are shown on the next accepted gameplay action. The client
forwards text and renders replies; it never implements inventory, lock, event or
quest rules. Demo mode retains its separate limited fixture commands. Verify with
`npm test`, `npm run lint`, and `npm run build`.

## Starten

From `Frontend/`:

```bash
npm ci
npm run dev
```

Open http://localhost:5173 for the live backend or
http://localhost:5173/?mock=1 for the isolated local UI demo. Vite proxies `/api`
to port 8080. Live gameplay requires PostgreSQL and the backend configured with
`APP_WORLD_CONTENT_PATH`; see [backend setup](../Backend/README.md).
The demo preserves its location in session storage when available and remains
usable when storage is blocked. Live school sign-in uses session storage.
Live guest play keeps its credential in page memory.

## Build version

The console header shows the running build's release version. GitHub Actions
passes the release tag as `VITE_APP_VERSION` to the frontend image build. Local
builds without a version show `Development build`. To check a versioned build
locally, set `VITE_APP_VERSION=v0.2.0` before `npm run build`, then run
`npm run preview`. In PowerShell, set `$env:VITE_APP_VERSION = 'v0.2.0'`.
For a manual frontend image build, use `--build-arg VITE_APP_VERSION=v0.2.0`.

## Session and command API

The **Enter the world** screen lets players join as guests or sign in with a
school account. The form keeps the name available when a request fails, shows a
localized error, and allows another attempt. The game welcome and command
examples appear after signing in and stay visible until the first command.

The client creates a guest session with `POST /api/sessions` or signs in with
`POST /api/sessions/school`. First-time school players choose a name after
successful credential verification. Existing school players resume with their
chosen name. When a name is taken, the form lets the player try another.
`GET /api/sessions/current` checks the current bearer credential. Tokens are sent only in the
Authorization header. Names never authorize access. Before loading the view after
signup, reconnect or retry, it calls idempotent `POST /api/game/start`. Enrollment
failure retains the token for a safe retry and does not create another identity.
The session endpoints return the backend shape
`{ "player": { "id": "…", "playerName": "…" }, "expiresAt": "…" }` (plus `token`
on creation); a response without `player.playerName` is rejected and no token is
stored. `tests/session.test.ts` pins this contract.

The browser sends a best-effort guest logout when the page closes. Reloading
or reopening starts a fresh guest session. A school player can sign in again
to recover the saved position and inventory. Serve the game over HTTPS before
using school sign-in outside localhost.

The **World administration** panel appears only for sessions marked as admin by
the backend. It can reload YAML or reset game data. Reset requires entering
`RESET` and returns the administrator to sign-in after it succeeds.
[Admin API and reset behavior](../Backend/README.md#world-administration)

In Vite development, API calls also log their endpoint, HTTP status and an
available backend error code to the browser console under `[Text Adventure API]`.
Network failures log only the error type. Request bodies, player names, tokens
and response text are never logged; production logging is disabled. The debug
panel shows the latest request issue and its status/code when available.

`POST /api/game/commands` sends `{ "text": "go east" }` unchanged, with the current
bearer token. The backend interprets commands and owns all rules and persistence.
`GET /api/game/view` returns the authorized location, optional directions, and
optional authoritative `{day,date,time}`. The UI accepts older location-only
responses, shows a placeholder for missing directions and hides missing time.
Between server snapshots, the header estimates the displayed time using the
default 20-real-minute game day. Server snapshots and the `time` command use
the authoritative clock, including custom server time scales.

Accepted commands return `{status:"ok",message,view}` with optional top-level
`inventory: {items:[{key,name,amount,weightKg}],weightKg,capacityKg}`. Inventory
is shown as an ASCII frame only when returned by a command, never on startup.
Optional `result` carries `{kind:"active-quests",quests:[{title,objectives}]}` or
`{kind:"game-time",gameTime:{date,time}}`. `show inventory`, `show quests`,
`time`, `look`, `take/drop/use/combine` and `talk to` use the same command pipeline.
The player name and logout button stay together on one line (E13-01).
To verify in Firefox, narrow the window with a long player name. The entire
profile moves below the clock as needed. If the name and button exceed even
that row, the name scales down beside Logout without wrapping, scrolling or
adding an ellipsis. Widening the window restores its normal size.

### Room panels (E13-01, E13-05, E13-07, E13-08)

Guests start with the welcome page alone. Any first command opens all three
panels, including a rejected command or a local map or debug command. Rejected
commands keep the current room data. Only the guest welcome page hides the
room overview. A first move such as `go north` immediately shows the destination,
directions and visible objects (E02-05, E13-05). Players and People show
the visible players and NPCs beside the terminal. The local `players` command
uses the same panel. Possible interactions lists the actions for the selected page.
Activity messages fade in and out at the bottom of the terminal, one every
four seconds. They remain in session history without replaying on pagination. Previous/Next and keyboard navigation restore the page's room snapshot.
A live update leaves an older selection in place. The existing five-second
clock refresh also detects NPC arrivals and departures in the same room. Narrow layouts place the three
panels above the terminal. Run `npm test -- tests/panels.test.tsx` to verify.


The authored backend sample starts its quest by talking to the teacher.

Gameplay rejections use HTTP 200 with `{status:"rejected",code,message}`.
Boundary errors use HTTP 400/409/500/501/503 with `{status:"error",code,message}`;
the client displays a rejection without replaying the command. Authentication,
permission and rate-limit errors have English fallbacks. Unknown outcomes refresh
the view; only the player can submit another command. Request deadlines are
30 seconds for commands and 10 seconds for view/enrollment requests.

## Real-time proxy

The browser consumes bearer-authenticated `GET /api/realtime` using fetch streams.
It validates protocolVersion 1, stream IDs and sequence ordering; frames are
bounded at 64 KiB. Heartbeats and malformed payloads do not become game messages.
It cancels readers on unmount, reconnects with backoff and fresh credentials, and
stops retrying denied credentials. There is no replay cursor or Last-Event-ID.

The backend sends metadata-only `resync-required` and `state-changed` notices.
Both trigger an authorized view refresh. A refresh updates the latest room
entry instead of adding another room block. If visible players, objects or NPCs
changed in the current room, a temporary activity message appears; unchanged views
stay silent. Notifications during command processing are coalesced and
refreshed afterward, so the player's own command response is not duplicated.
Older refreshes are cancelled so they cannot overwrite a newer command response.
If a background room refresh fails, the command field stays available. A later
push refresh or the five-second clock poll refreshes the current room’s NPCs and
interactions without adding a new room entry to the log (`E06-06`, `E13-08`).
Quest details arrive through command replies, not a second event protocol.

Both `nginx/default.conf.template` (component image) and `Docker/nginx.conf`
(release image) disable SSE buffering, caching and compression, preserve bearer
headers and use HTTP/1.1 with a 75-second read timeout. Outer proxies must also
allow streaming and timeouts above the backend heartbeat interval.

## Konsolenverlauf

The terminal shows one context page at a time. A command and its response stay
together, including the updated room view when available. Use Previous page and
Next page to review earlier contexts; click the history window to focus it, then
use Left/Right or A/B to change pages. New output always returns the terminal to
the newest page. In the command field, Up/Down recalls commands, and Escape
restores the draft. The input keeps over-limit drafts for correction and waits
for text composition before sending.

## Abmelden

Über **Log out** neben dem Spielernamen kannst du zur Begrüßung und
Namenseingabe zurückkehren. Erst nach der Bestätigung werden der lokale
Spielverlauf und die Sitzungsdaten geleert. **Cancel** lässt das Spiel offen.

## Hilfe im Spiel

Vor dem Spielstart erklärt der Verlauf das Spiel, die Anmeldung per
Spielername und zeigt Beispiele für Befehle. Nach dem Anlegen einer Sitzung steht vor der ersten Raumansicht
der Hinweis auf `help`. Die englischen Texte liegen in `src/content/en.ts`.

Type `help` (case-insensitive, with surrounding whitespace allowed) for the local
English player guide: exploration, one-tile movement, examining and using items,
backpack weight, combinations, conversations, quests, time and console controls.
The guide in `src/content/help.en.ts` is also used by the offline `Game help`
disclosure and works without a server request. Demo mode has its own instructions
for the supported sample commands. The frontend does not fetch `/api/help` or
append developer API documentation to the player's conversation (`E13-02`,
`E13-11`). Verify with `npm test`, `npm run lint` and `npm run build`.

The school grid is always shown beside the console output once a game view is
loaded, in every room (no command needed). **Requirement deviation:** `E13-03` (Must) says there is no permanently visible map. The always-visible map was explicitly requested and deliberately deviates from that row; `functional-requirements.md` is unchanged, so the team must confirm or reprioritize `E13-03`. A highlighted `●` (`playerMarker` in
`src/content/map.en.ts`) replaces the first character of the player's own field.
Its position comes from the view's `location.position` `{x,y,z}`: the header row
`00 01 02 …` defines column zero, each x field is three characters wide and each
interior row is labelled with its y number (`splitAtPlayer`). z `0` shows the
ground floor, `1` the upper floor; the panel follows floor changes and scrolls the
marker into view. `map eg` / `map og` look at another floor (notice: you are on
another floor) until the player changes floors; `map` / `show map` follow the
player again. `hide map` only shows a notice because the map stays visible.
Positions outside both grids (for example z `-1`) or views without `position`
show the map without a marker. The ground-floor grid labels Wurzinger’s office
`WU`. New players start in Main Hall, the EG field `@` (x=25, y=21); `==` marks
the EG/OG stair landings, and Main Hall OG is the OG `@`. The panel loads the
shown diagram from `Story/map/Map.md` through `GET /api/game/map?floor=eg|og`
every two seconds; signing out removes the panel and stops the requests. If a
request fails, the panel keeps the last successful diagram or uses the bundled
copy. Demo mode uses the bundled copy (without a marker, since the demo views have
no position). Verify with `npm test -- tests/map-panel.test.tsx`.
Edit the fenced ASCII diagram in that file to change the display without rebuilding
the frontend or restarting the backend. Keep the EG design consistent with
`Story/map/grid_map_sketch.md` lines 34–115. Map.md changes presentation only.
Tile connections and movement remain defined by the backend world content
(`E13-03`, `E13-04`).

## Befehlsverarbeitung

`Processing command…` remains visible while a command is pending. Duplicate
submissions are blocked; reduced-motion settings disable the loading animation.

## Englische Texte (E13-02)

Client labels, placeholders, error fallbacks and formatting live in
`src/content/en.ts`; help is in `src/content/help.en.ts`. Game narrative comes from
the backend. The UI is text/ASCII; its always-visible map is an ASCII text diagram
with a single-character player marker.

## Laufzeitdiagnose

Mit **Alt+Shift+D** oder dem lokalen Textbefehl `debug` lässt sich die Diagnose
ein- und ausblenden. Sie steht neben der Konsole und auf schmalen Bildschirmen
darunter. Sie zeigt den aktuellen Konsolenzustand sowie Fehler mit Vorgang,
Meldung, Fehlercode und verfügbarem HTTP-Status. Unter „Current location“ stehen
mit aktiver Session zusätzlich Raum, Kachel-Key und Koordinaten `x/y/z` aus
`GET /api/debug/location`; sie werden nach jedem neuen Konsoleneintrag neu geladen,
also auch bei Bewegungen innerhalb eines Raums. Im Demo-Modus oder bei einem Fehler
bleibt nur der Raumname stehen. Tests: `tests/debug-location.test.tsx`.
Ein erfolgreicher Serverbefehl
markiert den letzten Befehlsfehler als behoben. Zugangsdaten, rohe HTTP-Antworten
und Stacktraces werden dort nicht angezeigt.

## Laufende Spieluhr

Die sichtbare Uhr zählt zwischen Serverantworten weiter. Wie in der
Standardkonfiguration entsprechen 20 reale Minuten einem Spieltag, also
72 Spielminuten pro realer Minute. Erfolgreiche Spielansichten gleichen die
Anzeige mit dem Server ab. Bei bereiter Konsole erfolgt dieser Abgleich alle
fünf Sekunden ohne neuen Verlaufseintrag. Während eines Befehls pausiert die
Abfrage und bei einem Fehler zählt die Anzeige vom letzten Stand weiter.
Der Server liefert die Zeit nur minutengenau und übermittelt die konfigurierte
Geschwindigkeit nicht. Bei einer abweichenden Serverkonfiguration bleibt der
Zwischenstand daher eine Schätzung bis zum nächsten Abgleich.

## Tests, lint and build

```bash
npm test
npm run test:person3
npm run lint
npm run build
# Optional real nginx integration test, explicitly requires nginx:
NGINX_BINARY=/path/to/nginx npm run test:proxy
```

In PowerShell set `$env:NGINX_BINARY = 'C:/tools/nginx/nginx.exe'` first.
Vitest includes only `tests/**/*.test.{ts,tsx}`. The separate Node proxy suite
tests both production nginx configurations with a hidden test process, fake
upstream, heartbeats, authentication and cancellation. It fails if nginx is absent.
CI runs the frontend Vitest suite, lint and build. Tests cover partial views,
sessions/enrollment/retries, command rendering, bounded SSE parsing, reconnects
and deferred refresh without command resubmission (E02-06, E08-03, E10-02/E10-07,
E13-01/E13-05/E13-06/E13-08/E13-09, NFR-06/NFR-10).
Regression checks also render a location-only response with no fabricated clock and verify that an aborted older refresh cannot overwrite the result of a newer command.

Carla command integration (E01-02–E01-07, E14-01–E14-03): unknown deterministic
commands now fall back to the configured school AI. Set AI_API_KEY in the root
.env for Compose, or the process environment for Maven; AI_BASE_URL defaults to
https://carla.htl-kaindorf.at/api and AI_MODEL to kaindorf/Qwen3.5-9B.
No key means deterministic-only operation. No key is sent to the browser or stored
in game snapshots. actions.yaml supplies bounded, validated instructions/schema;
TIME and QUESTS are supported, direct START_QUEST remains unsupported.
Visible context is read in a short read-only transaction, then the provider is
called without any open transaction/world lock. Recognized proposals are executed
only after reloading current state under the world lock, checking player version
and visible-context equality, and running the normal engine validation. Concurrent
changes produce CONFLICT instead of applying stale intent. Failures/malformed
responses return AI_UNAVAILABLE without saves; unclear input can ask a bounded
clarification question. HTTP response bodies are capped at 64 KiB, connect timeout
is 2 seconds and read timeout 8 seconds, with at most two attempts.
The frontend uses the same command endpoint/loading/history and never contacts
Carla directly. Provider testing for this integration uses simulated responses;
a real Carla request is deliberately not run without an explicitly configured key.
