# Text-Adventure – API & GameEngine-Schnittstelle

Der Befehlsendpunkt `POST /api/game/commands` prüft eine Bearer-Session und liefert strukturierte Antworten. `POST /api/commands` bleibt als kompatibler Alias verfügbar. Solange die reine Java-Engine keine autoritativen Spielzustände aus der Datenbank erhält, liefert der Endpunkt für gültige Anfragen `501`. Die Session- und Datenbankverträge stehen in [README.md](README.md).

## Grundannahmen

- Es gibt **eine gemeinsame, persistente Welt** für alle Spieler (E10-01, E10-03). Jeder Spieler hat genau eine Position darin. Nimmt ein Spieler die Kreide, ist sie für alle weg (E10-04).
- Der Server ist die einzige Wahrheit (NFR-05). Das Frontend schickt nur Text und zeigt an, was zurückkommt (E13-09).
- Alle Endpunkte liegen unter `/api/...`. Das ist die Konvention aus `Backend/README.md`, und Vite leitet im Dev-Modus nur `/api` ans Backend weiter.
- Texte für Spieler sind Englisch und stehen in `messages.properties`, nicht im Code (E13-02). Namen und Beschreibungen kommen aus `Story/content-yaml/`.
- Das Frontend schickt **nie** eine autorisierende `userId`, `playerId` oder `sessionId`. Welcher Spieler gemeint ist, bestimmt das Backend über `CurrentPlayerResolver` und den geprüften undurchsichtigen Bearer-Token. Ein Name allein autorisiert keinen Zugriff; es gibt keinen Demo-Fallback, kein JWT und keine Passwortanmeldung.

## Frontend-API

### `GET /api/game/view`

Geplanter Endpunkt für die aktuelle Ansicht des Spielers. Das Frontend ruft ihn beim Laden auf und nach einem Fehler mit unbekanntem Befehlsresultat.

**Response `200 OK`:**

```json
{
  "location": {
    "name": "Entrance Hall",
    "description": "You are standing inside the school entrance."
  },
  "directions": {
    "north": "A corridor stretches ahead.",
    "east": "You see a classroom door.",
    "south": "The entrance doors are closed.",
    "west": "There is a wall."
  },
  "gameTime": { "day": 1, "time": "08:15" }
}
```

- `location.description`: Beschreibung der aktuellen Kachel. `location.name` ist der Name des Raums, zu dem die Kachel gehört (E03-01). Solange es im Code noch keine Räume gibt, steht dort der Tile-Key.
- `directions`: Alle vier Richtungen sind **immer** gesetzt. Gibt es in einer Richtung eine Kachel, steht dort deren Beschreibung. Sonst kommt ein fester Text aus `messages.properties` (z. B. `There is a wall.`) (E04-04, E13-05).
- `gameTime`: `day` ist eine ganze Zahl ab 1, `time` hat das Format `HH:mm`. Beides kommt aus der Spieluhr des Backends (E08-01, E08-03).
- Ist der Spieler noch nicht in der Welt, setzt ihn das Backend beim ersten Aufruf auf die Startkachel aus `world.yaml` (E02-06). Wer zurückkommt, steht wieder dort, wo er aufgehört hat, mit seinem Inventar (E11-05).

### `POST /api/game/commands`

Empfängt einen Befehl für den durch die Session identifizierten Spieler. Die folgenden `200`-Antworten setzen einen angeschlossenen Spielbetrieb voraus.

**Request:**

```json
{ "text": "take the chalk" }
```

`text` ist Pflicht, muss ein String sein, darf nicht leer sein und höchstens 1000 Zeichen haben (wie `CommandRequest` im `backend`-Branch).

**Response `200 OK`, Befehl ausgeführt:**

```json
{
  "status": "ok",
  "message": "You walk east.\nYou can see: Chalk, Blackboard, The Teacher.",
  "view": {
    "location": { "name": "Classroom", "description": "A classroom with a blackboard." },
    "directions": {
      "north": "There is a wall.",
      "east": "There is a wall.",
      "south": "There is a wall.",
      "west": "A long hall."
    },
    "gameTime": { "day": 1, "time": "08:17" }
  }
}
```

`message` kann mehrere Zeilen haben, getrennt durch `\n`. Das Frontend zeigt sie mit `white-space: pre-wrap` richtig an. `view` hat genau das Format von `GET /api/game/view` und zeigt den Zustand **nach** dem Befehl.

Bei einem erfolgreichen Inventarbefehl enthält die Antwort das Feld `inventory` auf derselben Ebene wie `view` (E05-02, E05-04, E05-09, E13-06).

```json
{
  "status": "ok",
  "message": "You are carrying: Battery (3), Flashlight.\nWeight: 0.8 / 20 kg",
  "view": {
    "location": { "name": "Classroom", "description": "A classroom with a blackboard." },
    "directions": {
      "north": "There is a wall.",
      "east": "There is a wall.",
      "south": "There is a wall.",
      "west": "A long hall."
    },
    "gameTime": { "day": 1, "time": "08:17" }
  },
  "inventory": {
    "items": [
      { "key": "battery", "name": "Battery", "amount": 3, "weightKg": 0.1 },
      { "key": "flashlight", "name": "Flashlight", "amount": 1, "weightKg": 0.5 }
    ],
    "weightKg": 0.8,
    "capacityKg": 20
  }
}
```

- `GameEngine.inventory(gameState)` liefert die Einträge nach `key` sortiert. Jeder Eintrag enthält die Stückzahl `amount` und das Gewicht `weightKg` je Stück in Kilogramm. Ein leerer Rucksack hat `items: []`.
- `inventory.weightKg` und `capacityKg` sind das Gesamtgewicht und das Gewichtslimit in Kilogramm. Das Frontend verwendet die vom Server gelieferten Zahlen für den ASCII-Rahmen.
- Das Feld `inventory` ist auf erfolgreiche Inventarbefehle beschränkt. `result` liefert die zusätzlichen Daten für Quest- und Zeitabfragen.

| `result.kind` | Zusätzliche Felder |
|---|---|
| `active-quests` | `quests` mit `title` und `objectives` (Liste von Texten) pro Quest |
| `game-time` | `gameTime` mit `date` und `time` als Texte |

**Response `200 OK`, Befehl nicht erlaubt (am Spielzustand ändert sich nichts):**

```json
{ "status": "rejected", "code": "LOCKED", "message": "The way is locked. You need something to open it." }
```

| `code` | Bedeutung |
|---|---|
| `UNKNOWN_COMMAND` | Der Text ließ sich keinem Befehl zuordnen (E01-05). |
| `MOVE_BLOCKED` | Keine Verbindung in diese Richtung, oder das Ziel ist nicht begehbar oder blockiert (E02-04). |
| `TILE_OCCUPIED` | Auf der Zielkachel steht schon ein anderer Spieler (E02-04, E10-04). |
| `LOCKED` | Der Weg ist versperrt, und der Spieler hat das nötige Item nicht. Wo es liegt, wird nicht verraten (E03-03, E03-04, E03-07). |
| `NOT_HERE` | So etwas ist hier nicht zu sehen (E04-06). |
| `NOT_CARRIED` | So ein Item hat der Spieler nicht dabei. |
| `AMBIGUOUS` | Die Wörter passen auf mehrere Dinge. Die Antwort fragt nach: „Which one do you mean: Blue Pen or Red Pen?“ (E01-07). |
| `CANNOT_TAKE` | Objekte (z. B. die Tafel) und NPCs kann man nicht aufheben (E04-06). |
| `TOO_HEAVY` | Mit dem Item wäre das Gewichtslimit überschritten (E05-04). |
| `STACK_FULL` | Von dem Item trägt der Spieler schon so viele, wie `maxStack` erlaubt. |
| `NO_EFFECT` | Für diese Kombination gibt es keine Regel in `recipes.yaml` (E05-07). |
| `WORLD_ERROR` | Die gespeicherte Position oder die Weltdaten passen nicht zusammen. |

Ein Befehl, der im Spiel nicht geht, ist **kein HTTP-Fehler**, sondern `200` mit `status: "rejected"`. Das Frontend zeigt nur `message` an. `code` ist für Logs und Tests da.

### Befehle

Der `CommandParser` versteht diese englischen Formulierungen. Groß-/Kleinschreibung, `the`/`a`/`an`/`my` und Satzzeichen am Ende sind egal. Die Befehle entsprechen den Aktionen in `Story/content-yaml/actions.yaml`, damit die KI später dieselben Befehle liefern kann (E01-02).

| Befehl | Beispiele | `actions.yaml` |
|---|---|---|
| Umsehen | `look`, `look around`, `l` | `LOOK` |
| Gehen | `north`, `go east`, `to the left`, `n`, `e`, `s`, `w` | `MOVE` |
| Anschauen | `look at the blackboard`, `examine chalk`, `x key` | `LOOK_AT` |
| Aufheben | `take the chalk`, `pick up red pen`, `pick the key up`, `grab battery` | `PICK_UP` |
| Ablegen | `drop chalk`, `put down the key` | `DROP` |
| Benutzen | `use key`, `use chalk on blackboard`, `use flashlight with battery` | `USE_ITEM` |
| Kombinieren | `combine flashlight with battery`, `combine flashlight and battery` | `COMBINE_ITEMS` |
| Reden | `talk to the teacher`, `speak with janitor` | `TALK` |
| Inventar | `inventory`, `i`, `show backpack` | – |
| Hilfe | `help` | – |

Ziele wie „chalk“ löst die Engine gegen das auf, was der Spieler gerade sieht oder trägt: zuerst der genaue Key (`working-flashlight`), dann der genaue Name, dann Namen, die alle Wörter enthalten. Passen mehrere gleich gut, kommt `AMBIGUOUS` statt einer Vermutung.

### Fehler

| Status | Wann | Body |
|---|---|---|
| `400 Bad Request` | Kein gültiges JSON, `text` fehlt, ist kein String, ist leer oder zu lang | `{ "status": "rejected", "code": "INVALID_REQUEST", "message": "..." }` |
| `401 Unauthorized` | Kein gültiger Bearer-Token; die aktuelle Session-Prüfung ist bereits vorhanden | Aktuell `{ "message": "..." }` und `WWW-Authenticate: Bearer` |
| `409 Conflict` | Gleichzeitige Änderung, die Transaktion wurde abgebrochen | kein Body |
| `500 Internal Server Error` | Unerwarteter Fehler | kein Body, keine Stacktraces (NFR-10) |
| `501 Not Implemented` | Der autoritative Spielbetrieb ist noch nicht angeschlossen | `{ "status": "rejected", "code": "COMMANDS_UNAVAILABLE", "message": "..." }` |

Bei einer bekannten Ablehnung kann das Frontend den Fehler direkt anzeigen. Bei einem unklaren Befehlsresultat lädt es die Spielansicht erneut.

### Bestehende Spieler-Sessions

`POST /api/sessions` nimmt `{ "playerName": "Explorer" }` entgegen und erstellt immer eine neue UUID mit geheimem Token. `GET /api/sessions/current` setzt dieselbe Identität mit `Authorization: Bearer <token>` fort; `DELETE /api/sessions/current` widerruft den Token serverseitig. Die absolute Laufzeit ist standardmäßig 30 Tage; ungültige, abgelaufene und widerrufene Tokens liefern `401` mit einer festen englischen Meldung. Nur der Token-Hash wird gespeichert. Namen dürfen mehrfach vorkommen und können bestehende Identitäten nicht wiederherstellen. Vollständiger Vertrag und Einschränkungen: [README.md](README.md#player-identity-and-sessions) (`E10-05`, `E10-07`, `NFR-05`, `NFR-07`). LDAP-, Passwort- und JWT-Anmeldung sind nicht Bestandteil dieses Vertrags.

## GameEngine ↔ Backend (Java)

Paket: `at.htl.textadventure.engine`

Die Engine kennt weder HTTP noch die Datenbank noch die Spieluhr. Sie bekommt den geladenen Zustand und einen **schon geparsten, typisierten** Befehl und gibt einen neuen Zustand zurück. Speichern macht das Backend, und zwar **bevor** es die HTTP-Antwort schickt.

```java
public interface GameEngine {
    EngineResult execute(EngineRequest request);          // Befehl prüfen und ausführen
    Optional<TileLookResult> view(GameState gameState);   // für GET /api/game/view und "view"
    InventoryView inventory(GameState gameState);         // strukturierte Anzeige des Rucksacks (read-only)
}

public record InventoryView(List<Entry> items, double weightKg, double capacityKg) {
    public record Entry(String key, String name, int amount, double weightKg) {}  // Gewicht pro Stück
}

public record EngineRequest(GameState gameState, GameCommand command) {}

// Zustand für einen Befehl: der handelnde Spieler + die gemeinsame Welt
public record GameState(PlayerState player, WorldState world) {}

public record PlayerState(
        String tileKey,                       // Position
        Map<String, Integer> inventory,       // Item-Key → Anzahl
        Map<String, String> dialogNodes) {}   // NPC-Key → aktueller Dialog-Knoten

public record WorldState(
        Map<String, Map<String, Integer>> itemsByTile,  // Kachel → Items, die dort liegen
        Map<String, String> npcTileKeys,                // NPC-Key → Kachel
        Set<String> occupiedTileKeys) {}                // Kacheln der anderen Spieler

public sealed interface EngineResult {
    List<EngineMessage> messages();
    record Accepted(GameState updatedState, List<EngineMessage> messages) implements EngineResult {}
    record Rejected(RejectionCode code, List<String> args) implements EngineResult {}
}

public record EngineMessage(String key, List<String> args) {}   // Text-Key + Werte für {0}, {1}, ...
```

- `GameCommand` (`Look`, `Move`, `LookAt`, `PickUp`, `Drop`, `UseItem`, `CombineItems`, `Talk`, `Inventory`, `Help`) und `CommandParser` liegen im Paket `command`, `WorldMap`, `MovementRules` und `TileLookRules` im Paket `domain` vom Backend-Team.
- Jede `EngineMessage` ist eine Zeile. Das Backend rendert sie mit `MessageSource` von Spring (`messageSource.getMessage(key, args.toArray(), Locale.ENGLISH)`) und verbindet sie mit `\n` zu `message`.
- `Rejected` heißt immer: **nichts speichern** (E02-04, E04-06).
- Die statische Welt (`GameContent`, siehe unten) bekommt `DefaultGameEngine` einmal im Konstruktor. Sie bleibt im RAM.
- Die Engine bekommt nie den rohen Text. Später übersetzt die KI Text, den der Parser nicht versteht, in einen `GameCommand` (E01, E14-01). Die Engine bleibt dabei gleich, und die KI kann den Zustand nicht selbst ändern.

### Inhalte aus `Story/content-yaml` (Paket `worlddefinition`)

`GameContent` hält die explizit übergebenen statischen Inhalte. Ein späterer YAML-Import kann dieses Modell erstellen; ein solcher Import oder eine Startup-Anbindung existiert noch nicht. `GameContent.builder(...).build()` prüft Verweise (Start-Kachel, Kacheln von Items, Objekten und NPCs, Dialog-Knoten, Rezept-Zutaten, Schlösser) und sammelt Validierungsfehler (Grundlage für `E12-05`). Die folgende Tabelle beschreibt eine vorgeschlagene Zuordnung, keinen vorhandenen Import.

| Java | YAML | Felder |
|---|---|---|
| `WorldMap` (Backend-Team) | `rooms.yaml` → `tiles`, `connections` | Kacheln und Verbindungen |
| `GameContent.startTileKey()` | `world.yaml` → `startTileKey` | |
| `ItemDefinition` | `items.yaml` | `key`, `name`, `description`, `weight`, `maxStack` (`stackable: false` = 1), `initialTileKey` |
| `ObjectDefinition` | `objects.yaml` | `key`, `name`, `description`, `tileKey`, `properties.lookText` |
| `NpcDefinition` | `npcs.yaml` | `key`, `name`, `description`, `initialTileKey`, `dialogKey` |
| `DialogDefinition` | `dialogs.yaml` | `nodes` mit `key`, `text`, `choices` (`text`, `nextNodeKey`) |
| `RecipeDefinition` | `recipes.yaml` | `inputItemKeys`, `targetObjectKey`, `resultItemKey`, `consumeInputs` |
| `ExitLock` | `rooms.yaml` → `connections[].doorKey` | siehe offene Punkte |
| `carryCapacityKg` | – (Standard 20 kg) | Gewichtslimit pro Spieler (E05-04) |

`WorldState.initial(content)` liefert einen initialen Snapshot: Items und NPCs auf ihren Startkacheln. `PlayerState.startingAt(content.startTileKey())` liefert den Snapshot eines neuen Spielers. Diese Methoden speichern nichts und werden beim Anwendungsstart nicht automatisch aufgerufen. Eine spätere Integration darf Initialzustände nur bei fehlenden Laufzeitdaten anlegen und niemals gespeicherten Fortschritt zurücksetzen.

### Geplanter Ablauf mit angeschlossenem Spielbetrieb

```text
Frontend
  → CommandController     POST /api/game/commands, prüft das JSON (sonst 400)
                           CurrentPlayerResolver: geprüfte Session-UUID
  → GameCommandService    alles in einer Transaktion:
      1. CommandParser           Text → GameCommand, sonst Rejected(UNKNOWN_COMMAND)
      2. GameState laden         unter WorldTransactions.inWorld: Spieler + gemeinsame Welt
      3. GameEngine.execute
      4. bei Accepted:           geänderte Teile speichern (alter und neuer Zustand vergleichen)
      5. GameEngine.view         + Spielzeit → view
      6. bei Inventory:          GameEngine.inventory → inventory
  → Response                     { status, message, view[, inventory][, result] } bzw. { status, code, message }
```

### Persistenz

Die folgende historische Schema-Skizze aus dem `db`-Branch ist **kein implementierter Persistenzvertrag**. Das zusammengeführte Backend verwendet die unveränderte Welt-/Spielerpositionsmigration V1 und die Session-Migration V2 aus [README.md](README.md#persistence-contracts-and-er-model). `engine.PlayerState` und `persistence.PlayerState` sind unterschiedliche Snapshots; der Adapter für Inventar/Dialog/Welt-Items fehlt. Weitere Tabellen müssen mit dem Persistence-Entwickler als neue Migrationen abgestimmt werden. Vorgeschlagene Zuordnung aus dem alten Entwurf:

| Was | Wo |
|---|---|
| Spieler | `players` (`username`) |
| Die gemeinsame Welt | eine Zeile in `game_sessions` |
| Spieler in der Welt | `session_players` |
| `PlayerState.tileKey` | `player_positions.tile_key` (+ `room_key`) |
| `PlayerState.inventory` | `player_inventory` (`item_key`, `quantity`) |
| `PlayerState.dialogNodes` | fehlt noch im Schema, siehe unten |
| `WorldState.itemsByTile` | fehlt noch im Schema, siehe unten |
| `WorldState.npcTileKeys` | `session_npc_states.current_tile_key` |
| `WorldState.occupiedTileKeys` | aus `player_positions` der anderen Spieler |
| Statische Inhalte | `game_content` (YAML-Import), beim Start in `GameContent` geladen |

## Aus der alten Game-Logic-Bibliothek

Die Bibliothek `textadventure-gamelogic` vom 14.10. wurde mit diesem Stand zusammengeführt.

**Übernommen:** look, Bewegung, Gegenstand anschauen, aufheben, ablegen (war dort noch ein TODO), Inventar, benutzen/kombinieren (dort ein TODO, jetzt über `recipes.yaml`), mit NPCs reden, Hilfe, versperrte Wege (`lockedBy` → `ExitLock`), Item-Suche über Namen, nie den übergebenen Zustand verändern.

**Geändert:** Texte auf Englisch und in `messages.properties` (E13-02). Inhalte aus `Story/content-yaml` statt `school.json`. Gemeinsame Welt statt eigener Kopie pro Spieler (E10-04). Kacheln über Verbindungen aus `rooms.yaml` statt über ein x/y-Raster.

**Nicht übernommen**, weil es in `actions.yaml` bzw. im YAML-Format keine Entsprechung gibt: `search` mit versteckten Items, an die Tafel schreiben mit freiem Text, NPCs Items geben (`give`). Wenn ihr das wollt, muss das Story-Team zuerst das Format erweitern.

**Sentence Transformer (DJL):** nicht übernommen. Er bringt mehrere hundert MB PyTorch ins Backend, und laut E14-02 soll bevorzugt die KI der Schule verwendet werden. Als KI-Adapter (E14-03) kann er später wieder dazukommen, wenn das Team das so entscheidet.

## Stand

**Als reine Java-Bibliothek umgesetzt:** Befehle aus der Tabelle oben, strukturierte Inventaransicht, explizite Welt-Snapshots, Gewichtslimit, `maxStack`, versperrte Wege, Dialog-Snapshots pro Spieler, Rezepte und Validierung übergebener Inhalte. Die Engine besitzt keine autoritative Datenbankanbindung. Eigene Tests und die vorhandenen Parser-Tests prüfen dieses Bibliotheksverhalten; tatsächliche Verifikation und Befehle stehen in [README.md](README.md).

**HTTP-Vertrag umgesetzt:** `POST /api/game/commands` validiert Eingaben und Sessions und serialisiert die typisierten Ergebnisse aus dem Application Layer. Die laufende Anwendung liefert bis zur Engine-Anbindung eine strukturierte `501`-Antwort. Controller-Tests prüfen auch die `200`-Antworten mit vorgegebenen Ergebnissen.

**Noch nicht umgesetzt:** `GET /api/game/view`, Engine-Orchestrierung, Laden/Speichern der Engine-Snapshots über die Datenbank, YAML-Import in `GameContent`, Spieluhr, Quests (E09), Events (E07), NPC-Tagesabläufe (E06-06). Spieler-Sessions und interne Positionspersistenz existieren bereits separat.

**Offene Punkte zur Abstimmung:**

- **Backend:** Engine und Spielzustand über die gemeinsame Befehls-API anbinden und `GET /api/game/view` ergänzen.
- **DB:** Persistenz für Welt-Items, Inventar und Dialog-Fortschritt muss noch abgestimmt werden. Kollisionen bleiben eine Spielregel; eine zusätzliche Belegungs-Constraint darf nicht ohne Abstimmung ergänzt werden. Der Persistence-Entwickler besitzt Migrationen unter `db/migration/`; V1 und V2 sind bereits vergeben und bleiben unverändert. Neue Migrationen erhalten die nächste abgestimmte Versionsnummer.
- **Story-Team:** Was genau ist `doorKey` in `connections`? Die Engine braucht pro versperrtem Weg den Key des Items, das ihn öffnet. Wenn `doorKey` auf ein Objekt (die Tür) zeigt, braucht das Objekt ein Feld wie `requiredItemKey`. Außerdem: Bei Dialogen geht `talk` immer zur ersten Antwort weiter. Wenn Spieler Antworten auswählen sollen, brauchen wir einen eigenen Befehl dafür.
- **Frontend:** Session-Erstellung, private Token-Aufbewahrung, Reconnect und den `Authorization`-Header für den bestehenden Session-Vertrag integrieren.

## Änderungen gegenüber der vorigen Version

- Alle Pfade liegen jetzt unter `/api`.
- Request `{ "command" }` heißt jetzt `{ "text" }`, Response `{ "response" }` heißt jetzt `{ "status", "message", "view" }`.
- Geplant: `GET /api/game/view`.
- `POST /game` entfällt im Entwurf. Der erste Einstieg in die gemeinsame Welt bleibt Teil der späteren Engine-Anbindung.
- Die Engine bekommt einen `GameCommand` statt eines Strings. `sendToBackend` fällt weg, das Umbauen in JSON macht die API-Schicht.
- Der Zustand ist in Spieler und gemeinsame Welt aufgeteilt und liegt in den Tabellen des DB-Teams statt als JSONB pro User.
- Die ursprünglich skizzierte LDAP-/JWT-Anmeldung wurde durch den bestehenden Spieler-Session-Vertrag ersetzt; eine Frontend-Anbindung fehlt noch.
- Neu: alle Befehle aus der alten Game-Logic-Bibliothek, Inhalte aus `Story/content-yaml`.
