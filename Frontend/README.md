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
(siehe `vite.config.ts`). Die lokale Demo mit vorbereiteten Ansichten startet unter
`http://localhost:5173/?mock=1`. Der Produktionsbuild ruft das Backend auf.

Die Demo merkt sich den Standort im Sitzungsspeicher des Browsers. Wenn der Zugriff darauf
gesperrt ist, bleibt der Standort für die geöffnete Seite im Speicher. Nach dem Neuladen
kann die Demo dann am Eingang starten. Prüfe dies mit `go north` und `look` in der Demo.
Nach einem fehlgeschlagenen Demo-Start stößt `Reload game view` die Initialisierung erneut
an. Ein automatisierter Test simuliert einen fehlgeschlagenen Start und eine erfolgreiche
Wiederholung.

## Befehls-API

- `POST /api/game/commands` sendet den Freitext als JSON, z. B. `{"text":"go north"}` (`E01-01`, `E13-01`).
  Der Backend-Controller liefert HTTP 400 für ungültige Anfragen und HTTP 501,
  solange der Game-Engine-Anschluss fehlt.
  Beide Statuscodes führen auch bei fehlendem oder ungültigem Antworttext zu einer englischen
  Konsolenmeldung. Die Konsole bleibt danach eingabebereit.
- Der Client unterstützt für den späteren Spielbetrieb die vorgeschlagenen Antwortformen
  `{status:"ok", message, view}` und `{status:"rejected", code, message}`. Die dazu passende
  Spielansicht wird über den vorgeschlagenen Endpunkt `GET /api/game/view` geladen. Die
  endgültigen Spiel-DTOs und die Implementierung der Spielansicht stehen noch aus.
- Bei HTTP 404 oder 501 für die Spielansicht bleibt die Texteingabe verfügbar und der
  Verlauf zeigt, dass die Spielwelt fehlt. Bei anderen Startfehlern bietet die
  Oberfläche einen erneuten Leseversuch an. `Reload game view` setzt den Tastaturfokus
  zurück ins Eingabefeld. Sobald die Ansicht geladen ist, lässt sich dort weiterschreiben.
- Die Konsole akzeptiert nichtleeren Freitext bis zum aktuellen API-Limit von 1000
  UTF-16-Codeeinheiten. Bei zu langem Text zeigt sie den Hinweis am Eingabefeld und
  behält den Entwurf zur Korrektur. Sie zeigt verständliche Meldungen für abgelehnte
  Anfragen (`NFR-06`, `NFR-10`). Bei einem unklaren Befehlsresultat lädt der Client die
  Spielansicht neu. Eine erneute Befehlsanfrage löst der Spieler selbst aus.
- Der Client wartet bis zu 30 Sekunden auf einen Befehl und bis zu 10 Sekunden auf die
  Spielansicht oder die Hilfe. Bei einem Befehls-Timeout liest er die Spielansicht erneut.
  Läuft die Hilfeanfrage ab, bleibt die lokale Kurzanleitung verfügbar.

## Inventar (E05-02, E05-04, E05-09, E13-06)

`show inventory` zeigt den Rucksack als ASCII-Block im Verlauf. Die Startansicht
enthält keinen Inventarblock. Die erfolgreiche Befehlsantwort enthält optional
das Feld `inventory` mit `items: [{ key, name, amount, weightKg }]`, `weightKg`
und `capacityKg`. Das Gewicht eines Items gilt pro Stück. Für die Zeile
`Weight: 8 / 20 kg` zeigt die Konsole die gelieferten Gesamtwerte an.
Bei `TOO_HEAVY` erscheint die Ablehnung der Engine im Verlauf.

## Quests und Spielzeit (E08-06, E09-06)

`show quests` und `time` verwenden dieselbe Befehls-API. Die optionalen
Antwortdetails liegen unter `result`. Für Quests liefert der Server
`{ kind: 'active-quests', quests: [{ title, objectives }] }`, für Spielzeit
`{ kind: 'game-time', gameTime: { date, time } }`. Die Konsole zeigt die gelieferten
Ziele und Datumswerte direkt an. Ein zugestelltes Live-Ereignis
`{ kind: 'quest-update', quest: { title, objectives } }` kann über
`questUpdateEntry(event)` als Verlaufseintrag gerendert werden.

In der lokalen Demo (`/?mock=1`) lassen sich alle drei Abfragen ausprobieren.

## Spieler-Session und Live-Events (E10-02, E10-05, E10-07, E13-07, E13-08)

Beim Start fragt das Frontend eine vorhandene Session über `GET /api/sessions/current` ab. Ohne gültige Session kann der Spieler einen Namen eingeben; `POST /api/sessions` liefert die Spieleridentität und ein Bearer-Token. Der Client legt das Token im `sessionStorage` ab und hängt es als `Authorization: Bearer ...` an Ansichts-, Befehls- und Event-Anfragen. So kann dieselbe Browser-Session nach einem Reload fortgesetzt werden. Das Backend bleibt zuständig für Identität und Spielstand.

Der Client verbindet sich über `GET /api/events` mit einem authentifizierten SSE-Stream. Nachrichten werden im Verlauf angezeigt; Quest-Updates verwenden `{ kind: 'quest-update', quest: { title, objectives } }` und denselben Renderer wie Befehlsantworten. Mitgelieferte Views aktualisieren die Anzeige ohne Reload. Der Stream reconnectet mit wachsendem Abstand und sendet `Last-Event-ID` weiter. Vite leitet den Stream im Entwicklungsbetrieb weiter; Nginx deaktiviert das Buffering für `/api/events`.

Der Backend-Stand enthält derzeit noch keinen `/api/events`-Endpunkt. Die Frontend-Anbindung kann deshalb erst end-to-end geprüft werden, wenn der Backend-Push-Vertrag bereitsteht. Für lokale UI-Demos wird nur die Session simuliert; Live-Ereignisse werden nicht erzeugt.

## Tests, Lint und Build

```bash
npm test        # Frontend-Tests mit Vitest
npm run test:person3 # Inventar, Quests, Spielzeit und Konsolenanbindung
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
├── api/            HTTP-Clients und API-Typen
├── components/     Konsolenoberfläche
├── content/        Englische Oberflächentexte und Spielanleitung
├── game/           Anfragen und Verlauf der Konsole
└── mocks/          Entwicklungsdemo und Testdaten
```

## Konventionen

- Das Backend wird nur über relative Pfade aufgerufen (`fetch('/api/...')`), nie über eine feste URL.
  So funktioniert derselbe Code lokal, im Docker-Setup und später in Kubernetes.
- Alle Backend-Aufrufe liegen in `src/api/`.

## Konsolenverlauf

Neue Einträge scrollen mit, solange du am unteren Ende des Verlaufs bist. Beim Lesen älterer Einträge bleibt deine Position erhalten. Mit `Jump to latest` springst du zur neuesten Ausgabe und aktivierst das Mit­scrollen wieder. Den Verlauf und die Schaltfläche erreichst du per Tab.

Im Eingabefeld holt der Aufwärtspfeil zuvor gesendete Befehle aus dem Verlauf zurück. Mit dem Abwärtspfeil gelangst du wieder zum aktuellen Entwurf. Mit Esc kehrst du von jeder Stelle im Verlauf direkt zum Entwurf zurück. Du kannst einen zurückgeholten Befehl ändern und wie gewohnt absenden.

## Hilfe im Spiel

Ein Hinweis am Eingabefeld zeigt, wie du die Hilfe aufrufst. `help` zeigt im Verlauf eine kurze Anleitung zur Eingabe, zu `look` und zur Bewegung. Bei Verbindung zum Backend ergänzt `GET /api/help` die Anleitung mit dem Hilfetext des Servers. Schlägt der Abruf fehl, bleibt die Kurzanleitung verfügbar. Im lokalen Demo-Modus (`/?mock=1`) beschreibt `help` die verfügbaren Demo-Befehle.

Wenn die Spielansicht gar nicht geladen werden kann, lässt sich die Kurzanleitung mit `Game help` neben `Reload game view` öffnen.

## Befehlsverarbeitung

Während der Client auf die Befehlsantwort wartet, zeigt die Konsole `Processing command…` und sperrt die Eingabe vorübergehend. Der Status bleibt auch bei einer längeren serverseitigen KI-Verarbeitung aktiv. Die Oberfläche zeigt den Zustand der gesamten Anfrage an. Wenn reduzierte Bewegung im Betriebssystem eingestellt ist, bleibt das Wartesymbol statisch.

## Englische Texte (E13-02)

Die erste Version verwendet englische Texte. Frontend-eigene Beschriftungen, Statusmeldungen und die Formatierung der Spielzeit werden in `src/content/en.ts` gepflegt und über `src/components/uiText.ts` eingebunden. Der Titel in `index.html` ist der statische Browsertitel. Die Ortsbeschreibungen und Befehlsantworten im Spiel stammen aus der Spielansicht bzw. dem API-Ergebnis.

Mit `npm run dev` und `http://localhost:5173/?mock=1` lassen sich Beschriftungen, Richtungen und Spielzeit lokal prüfen.

Die lokale Demo bezieht englische Ortsbeschreibungen aus `src/mocks/views.json` und Befehlsantworten aus `src/mocks/messages.en.json`. In der Vorschau zeigen etwa `look`, `go north` und `go east` die Ausgabe für einen gültigen Befehl, eine Bewegung und einen blockierten Weg.

## Person 3 integration

The inventory, quest and time features from `person-3/inventory-quests-time`
use the shared console and authenticated client in `src/api/client.ts`.
Commands continue to use `POST /api/game/commands`. Inventory is the optional
 top-level `inventory` field with `items: [{ key, name, amount, weightKg }]`,
`weightKg` and `capacityKg`; quest and time replies use `result` as documented above.
Quest events and command replies share the history format. English UI strings
remain in `src/content/en.ts` (E13-02).

The earlier standalone command form, unauthenticated adapter and Node test runner
are superseded by this integration. `npm run test:person3` runs
`tests/person3.test.ts` and `tests/console-backend.test.tsx` with Vitest, covering
ASCII inventory, authoritative weight/rejections, quests, time, session forwarding,
startup without an inventory frame and preserved reply spacing. Run `npm test`,
`npm run lint` and `npm run build` for full frontend verification.