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

## Inventar, Quests und Spielzeit

Nach dem Start ist der Befehlsverlauf leer. Mit einem Backend, das die
strukturierten Antworten liefert, zeigen zum Beispiel `show inventory`,
`show quests` und `time` Inventar samt Traglast, aktive Quests samt Zielen
oder das aktuelle Spieldatum mit Uhrzeit im Verlauf an. Der Server interpretiert
den eingegebenen Text, prüft die Traglast und liefert die Ablehnung als Meldung.

### Vorschlag für die Integration mit Backend und Person 1

Der Adapter in `src/api/commands.ts` verwendet `POST /api/commands` mit
`{"text":"show inventory"}`. Antworten mit `message` allein bleiben lesbar.
Für strukturierte Antworten erwartet das Frontend zusätzlich `result`:

| `result.kind` | Weitere Felder in `result` |
| --- | --- |
| `inventory` | `inventory: { items: [{ name, quantity }], weightKg, capacityKg }` |
| `active-quests` | `quests: [{ title, objectives }]` mit Zielen als Liste von Texten |
| `game-time` | `gameTime: { date, time }` mit beiden Angaben als Anzeigetext |

Leere Inventare und Questlisten werden als leere Arrays geliefert.
Bei einer Ablehnung kann das Backend einen HTTP-Fehlerstatus mit
`{"message":"You cannot carry this item."}` zurückgeben. Die UI übernimmt
die Meldung in den Verlauf. Der Backend-Stand im lokalen Repository liefert
diese strukturierten Antworten noch nicht. Der Befehlseinstieg in
`CommandHistory.tsx` verbindet die aktuelle Startseite bis zur Integration
mit der gemeinsamen Konsole.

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
