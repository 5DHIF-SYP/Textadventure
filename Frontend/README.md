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
(siehe `vite.config.ts`). Die gemeinsame Konsole lädt ihre Startansicht über `GET /api/game/view`.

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

## Inventar, Quests und Spielzeit

Nach dem Start zeigt der Verlauf die Startansicht. Mit einem Backend, das die
strukturierten Antworten liefert, zeigen zum Beispiel `show inventory`,
`show quests` und `time` Inventar samt Traglast, aktive Quests samt Zielen
oder das aktuelle Spieldatum mit Uhrzeit im Verlauf an. Der Server interpretiert
den eingegebenen Text, prüft die Traglast und liefert die Ablehnung als Meldung.

### Vorschlag für die Integration mit Backend und Person 1

Die gemeinsame API in `src/api/client.ts` verwendet `POST /api/game/commands`
mit `{"text":"show inventory"}`. Erfolgreiche Antworten mit `status: "ok"`,
`message` und `view` können zusätzlich `result` enthalten.

| `result.kind` | Weitere Felder in `result` |
| --- | --- |
| `inventory` | `inventory: { items: [{ name, quantity }], weightKg, capacityKg }` |
| `active-quests` | `quests: [{ title, objectives }]` mit Zielen als Liste von Texten |
| `game-time` | `gameTime: { date, time }` mit beiden Angaben als Anzeigetext |

Leere Inventare und Questlisten werden als leere Arrays geliefert.
Bei Überlast kann das Backend wie bei anderen abgelehnten Aktionen
`{"status":"rejected","code":"OVERWEIGHT","message":"You cannot carry this item."}`
als Befehlsantwort liefern. Die UI zeigt die Meldung im Verlauf.

Im Entwicklungsserver zeigt `http://localhost:5173/?mock=1` die drei Abfragen
mit lokalen Beispieldaten. Für den regulären Betrieb liefert das Backend die Daten.

### Vorschlag für die Integration mit Person 4

Für ein zugestelltes Ereignis
`{ kind: 'quest-update', quest: { title, objectives } }` erzeugt
`questUpdateEntry(event)` aus `src/game/history.ts` einen Verlaufseintrag.
Person 4 hängt diesen an den gemeinsamen Verlauf an. `HistoryReply` rendert
den Eintrag. Abfrage und Update verwenden dasselbe Format für die Questziele.

Aus `Frontend/` führt `npm run test:person3` die Tests mit simulierten
HTTP-Antworten und einem Rendering-Test für den Startzustand aus.

## Konventionen

- Das Backend wird nur über relative Pfade aufgerufen (`fetch('/api/...')`), nie über eine feste URL.
  So funktioniert derselbe Code lokal, im Docker-Setup und später in Kubernetes.
- Alle Backend-Aufrufe liegen in `src/api/`.
