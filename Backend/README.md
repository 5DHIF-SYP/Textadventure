# Textadventure Backend

REST-API-Grundstruktur mit PostgreSQL/JDBC-Anbindung, Flyway, persistenten Spieleridentitäten/Sessions, einem deterministischen Parser für `look` und Bewegungsrichtungen sowie reinen Tile-Bewegungsregeln. Die Ausführung von Spielbefehlen über die API, persistente Spielzustände, Gameplay-Tabellen und KI sind noch nicht implementiert.
Java 21 + Spring Boot, gebaut mit Maven.

## Voraussetzungen

- Java (JDK) 21
- Docker mit laufender Engine für PostgreSQL und die Integrationstests (unter Windows: Docker Desktop mit Linux-Containern)
- Maven muss **nicht** installiert sein: Der Maven Wrapper (`mvnw` / `mvnw.cmd`) lädt die passende Version beim ersten Aufruf selbst herunter.

## Starten

Alle folgenden Befehle werden in `Backend/` ausgeführt.

### Backend und Datenbank mit Compose

1. `.env.example` nach `.env` kopieren (PowerShell: `Copy-Item .env.example .env`, macOS/Linux: `cp .env.example .env`). Eine vorhandene `.env` beibehalten.
2. In `.env` ein eigenes `POSTGRES_PASSWORD` setzen. Die Datei ist von Git und Docker-Build-Kontexten ausgeschlossen; nicht committen.
3. `docker compose up --build` ausführen.

Compose konfiguriert die Verbindung des Backends zur Datenbank und wartet auf deren Health-Check. Ohne Passwort bricht die Compose-Konfiguration ab. Der bestehende benannte Datenträger `db-data` bleibt erhalten. Der Datenbankport ist nur auf `127.0.0.1` veröffentlicht; das Backend erreicht PostgreSQL intern über `db:5432`.

Bei einem bestehenden Datenträger müssen Datenbankname, Benutzer und Passwort zu dessen vorhandener Konfiguration passen. Geänderte `POSTGRES_*`-Werte ändern bestehende Datenbankkonten nicht. Keine Volumes löschen oder neu initialisieren, um Anmeldedaten zu ändern; Änderungen an bestehenden Konten separat abstimmen. `docker compose down` erhält den Datenträger; `down -v` würde ihn löschen.

### Backend lokal mit Maven

Zuerst PostgreSQL starten (`docker compose up -d db`) oder eine vorhandene PostgreSQL-Instanz verwenden. Dann diese Umgebungsvariablen im Prozess/IDE setzen:

| Variable | Bedeutung |
|---|---|
| `SPRING_DATASOURCE_URL` | JDBC-URL, lokal z. B. `jdbc:postgresql://localhost:5432/textadventure` |
| `SPRING_DATASOURCE_USERNAME` | Datenbankbenutzer |
| `SPRING_DATASOURCE_PASSWORD` | Passwort dieses Benutzers |

Es gibt keine im Anwendungscode hinterlegten Zugangsdaten und keinen eingebetteten Datenbank-Fallback. Compose liest `.env`; Maven, die IDE und `java -jar` laden sie **nicht** automatisch. Für Compose verwendet `.env` die folgenden Variablen:

| Variable | Vorgabe / Zweck |
|---|---|
| `POSTGRES_DB` | `textadventure` |
| `POSTGRES_USER` | `textadventure` |
| `POSTGRES_PASSWORD` | Pflichtwert, keine Vorgabe |
| `POSTGRES_PORT` | `5432`, veröffentlichter lokaler Datenbankport |

Bei abweichendem Datenbanknamen oder Port die lokale JDBC-URL entsprechend anpassen. Danach starten:

```bash
./mvnw spring-boot:run        # macOS / Linux / Git Bash
.\mvnw.cmd spring-boot:run    # Windows PowerShell
```

Das Backend läuft dann auf http://localhost:8080.

- http://localhost:8080/api/hello – Test-Endpunkt
- http://localhost:8080/api/help – Lese-Endpunkt mit englischer API-Hilfe
- `POST http://localhost:8080/api/sessions` – Neue Spieleridentität und Session anlegen
- `GET/DELETE http://localhost:8080/api/sessions/current` – Session fortsetzen bzw. widerrufen (Bearer-Header)
- `POST http://localhost:8080/api/commands` – Befehlstext mit authentifizierter Spieleridentität übergeben
- http://localhost:8080/actuator/health – Health-Check (inkl. `/liveness` und `/readiness`)

Der Backend-Start benötigt eine erreichbare PostgreSQL-Datenbank mit gültigen Zugangsdaten. `/api/hello` und `/api/help` bleiben öffentlich; `/api/commands` benötigt jetzt eine gültige Session. `/actuator/health/readiness` berücksichtigt die Datenbankverbindung; Liveness prüft weiterhin nur den Prozesszustand. Health-Details und Zugangsdaten werden nicht öffentlich ausgegeben.

## Datenbank und Migrationen

Spring Boot konfiguriert den JDBC-Verbindungspool und führt Flyway vor erfolgreichem Start aus. Falsche Zugangsdaten, Verbindungs- oder Migrationsfehler verhindern den Start. Damit wird die Infrastruktur für `E12-01` / `E12-04` vorbereitet; persistente Spielzustände sind noch nicht implementiert.

Produktionsmigrationen gehören nach `src/main/resources/db/migration/`. Der Persistence-Entwickler besitzt und implementiert die abgestimmte `V1__create_player_sessions.sql`: nur Spieleridentität und Session-Metadaten, keine Gameplay-Tabellen, JPA-Entities oder Startup-Seeds. Das Identitäts-/Persistence-Interface und die API wurden vor der Implementierung abgestimmt. Weitere Schemaänderungen bleiben beim Persistence-Team; das spätere Gameplay-Modell einschließlich UML/ER (`E12-03`) bleibt abzustimmen. Flyway darf seine eigene `flyway_schema_history`-Tabelle verwalten.

Flyway validiert bereits ausgeführte Migrationen; später stets eine neue Versionsdatei ergänzen, keine angewendete Datei ändern. `clean` ist deaktiviert, automatisches Baseline-Anlegen ebenfalls. Ein bereits befülltes Schema ohne Flyway-Historie benötigt eine ausdrücklich abgestimmte Übernahme; es wird nicht stillschweigend als migriert angenommen. Spring-SQL-Initialisierung ist deaktiviert. Es werden beim Start keine bestehenden Daten zurückgesetzt oder gelöscht (`E11`, Grundlage).

Die Testmigration unter `src/test/resources/db/test-migration/` erstellt ausschließlich eine Testtabelle. Sie ist nicht Teil des Laufzeit-JARs und wird von der Anwendungskonfiguration nicht geladen.

## Player identity and sessions

This slice implements `E10-05`, identity reconnects for `E10-07`, server-controlled request identity (`NFR-05`), and minimal identity data (`NFR-07`). `E11-05` is **partial**: returning requests resolve the existing UUID, but position/inventory persistence and game rules are not implemented. The school-specific data-protection policy remains to be clarified. No account, password, email, IP address, user-agent or AI integration is added.

| Request | Contract |
|---|---|
| `POST /api/sessions` | JSON `{"playerName":"Explorer"}` creates a new player and credential atomically; returns `201` with `player`, `token`, `expiresAt`. No prior session is needed. |
| `GET /api/sessions/current` | Requires `Authorization: Bearer <token>`; returns `200` with `player` and `expiresAt`, never a token/hash. Reuse this on reconnect. |
| `DELETE /api/sessions/current` | Requires the bearer header; returns `204` and revokes only that credential. Player records and future saved state are preserved. |
| `POST /api/commands` | Requires the bearer header in addition to the existing command JSON. The resolved identity reaches the application service. Execution remains `501`. |

Creation response (illustrative; never put a real token in documentation or logs):

```json
{
  "player": { "id": "8dd332fb-8826-4491-96c2-76ca8420d001", "playerName": "Explorer" },
  "token": "<secret returned only by creation>",
  "expiresAt": "2026-12-25T12:00:00Z"
}
```

`playerName` must be a JSON string of 1–64 UTF-16 code units before trimming, contain a non-whitespace character and contain no ISO control characters. Leading/trailing Unicode whitespace is stripped. Nicknames are sufficient; do not enter personal details. Invalid types, names or JSON return `400` with a fixed English message. Non-JSON bodies return `415`. Names are nonunique display labels: **a name or UUID never authorizes access**. Extra identity fields in command JSON/query parameters cannot override the server-resolved player. Creation always creates a new UUID, including for a previously used name; clients must not use it as a reconnect operation.

Each token contains 32 cryptographically random bytes encoded as unpadded base64url. The server stores its SHA-256 hash only. Clients send it solely in a single Authorization header (scheme is case-insensitive); malformed, duplicate, missing, unknown, expired and revoked credentials get the same `401` message with `WWW-Authenticate: Bearer`. Cookies, body fields and URL/query tokens do not authenticate. Command body/type validation can return `400`/`415` before session resolution. Invalid requests never automatically create a player or fall back to a demo identity.

Expiry is absolute: the credential is invalid when `now >= expiresAt`, with no sliding extension on requests or restarts. The default lifetime is 30 days; set `APP_SESSIONS_TTL` (Spring property `app.sessions.ttl`) to e.g. `PT24H` or `30d`. Accepted values span one second to 365 days; invalid configuration fails startup. Configuration changes apply only to newly issued sessions. Timestamps use UTC and PostgreSQL microsecond precision. Local Maven/JAR processes read the variable directly; for Compose, pass it into the backend container using a Compose environment override (the current Compose file does not forward arbitrary host variables).

The returning client retains its token privately and calls `GET /api/sessions/current`, then uses the same header for commands. This resumes the UUID across connection loss, client restart and backend restart until expiry. **Lost, expired or revoked tokens cannot recover an identity by name.** There is no refresh, recovery or cross-device transfer workflow; creating a new session creates a different player. Expired rows and abandoned identities are retained; a retention/cleanup policy is future work and must preserve saved state.

Use HTTPS for any deployment beyond loopback development; configure TLS at the trusted reverse proxy or server and redact Authorization headers and creation response bodies in infrastructure logs. The backend's default port 8080 is plain HTTP for local development, so deployment must provide TLS. The API sets `Cache-Control: no-store` and `X-Content-Type-Options: nosniff` on API responses, including session errors. It issues no cookies and enables no cross-origin access. Bearer headers are explicitly attached by clients, so authentication does not rely on ambient cookie credentials. Keep tokens out of URLs, logs, shared files and AI context. Browser persistence remains a frontend decision: in-memory storage ends at reload; private retained storage is required for restart recovery and must account for script/XSS exposure. The frontend scaffold has no session UI/storage yet. Token possession grants access until expiry or revocation. There is no rate limiting on anonymous session creation in this slice. The bearer transport follows the header/security guidance in [RFC 6750](https://www.rfc-editor.org/rfc/rfc6750).

Agreed code boundaries:

- `domain/player/PlayerIdentity(UUID id, String playerName)` is server-assigned and has no HTTP dependency.
- `application/session/PlayerSessionStore` atomically creates identity + hashed credential, looks up `StoredPlayerSession` by hash, and revokes a hash without deleting the player. `persistence/JdbcPlayerSessionStore` implements this boundary transactionally; only the persistence developer owns production migrations.
- `application/session/PlayerSessionService` creates/authenticates/revokes tokens and checks expiry against an injectable `java.time.Clock`. It never reads or changes gameplay state. The raw token is returned only during creation; its Java `toString()` is redacted.
- `api/session/CurrentPlayerResolver.resolve(HttpServletRequest)` strictly reads the bearer header, calls that service and returns the authenticated player + expiry. Commands already use it. Future view and HTTP streaming endpoints must reuse it; no view/push endpoints are introduced here. Future long-lived streams must revalidate expiry/revocation using the same service before authorized delivery; a native browser WebSocket cannot directly set an Authorization header, so its eventual handshake contract still needs agreement. Do not put the token in a WebSocket URL.
- `GameCommandService.submit(PlayerIdentity player, String text)` receives the server-resolved identity and original text. It still performs no parsing or execution.

The current identity/session relationship (limited schema view, not the final gameplay UML/ER model):

```mermaid
erDiagram
    player_identity ||--o{ player_session : authenticates
    player_identity {
        uuid id PK
        varchar64 player_name "nonunique nickname"
    }
    player_session {
        varchar64 token_hash PK "SHA-256 hex; never raw token"
        uuid player_id FK
        timestamptz created_at
        timestamptz expires_at
    }
```

Foreign keys restrict player deletion; checks enforce nonblank/trimmed names, lowercase 64-digit hashes, and expiry after creation. V1 is additive and runs once; startup performs no identity/session resets, seeds or upserts. Resume never writes or overwrites player state.

PowerShell smoke check after starting PostgreSQL/backend (do not print `$session.token` or retain it in source files):

```powershell
$session = Invoke-RestMethod http://localhost:8080/api/sessions -Method Post -ContentType application/json -Body '{"playerName":"Explorer"}'
$sessionHeaders = @{ Authorization = "Bearer $($session.token)" }
Invoke-RestMethod http://localhost:8080/api/sessions/current -Headers $sessionHeaders
# Restart only the backend, retaining the PostgreSQL volume and this private token.
Invoke-RestMethod http://localhost:8080/api/sessions/current -Headers $sessionHeaders
# This authenticated command currently returns HTTP 501; it performs no action.
Invoke-RestMethod http://localhost:8080/api/commands -Method Post -Headers $sessionHeaders -ContentType application/json -Body '{"text":"look"}'
Invoke-RestMethod http://localhost:8080/api/sessions/current -Method Delete -Headers $sessionHeaders
# This now returns HTTP 401:
Invoke-RestMethod http://localhost:8080/api/sessions/current -Headers $sessionHeaders
```

For expiry smoke checks, start with `APP_SESSIONS_TTL=PT2S`, create a token, then repeat GET after two seconds; restore the default for normal development. Do not alter existing expiry rows to simulate reconnects.

## API-Hilfe

```http
GET /api/help
Accept: application/json
```

Antwort (`200 OK`):

```json
{
  "message": "Welcome to Textadventure.\n\nAvailable requests:\nGET /api/hello - Check the backend connection.\nGET /api/help - Read this help.\nPOST /api/sessions - Create a new player and receive a private session token.\nGET /api/sessions/current - Resume your player identity with your session token.\nDELETE /api/sessions/current - Revoke your session token.\nPOST /api/commands - Submit command text with your session token (execution is not implemented).\n\nSend your token in the Authorization: Bearer <token> header. Keep it private.\nA name alone cannot recover a player. Lost, expired or revoked tokens cannot resume an identity.\n\nGameplay commands are not available yet."
}
```

PowerShell: `Invoke-RestMethod http://localhost:8080/api/help`

Der Controller bildet nur die HTTP-Antwort ab. `application/HelpService` lädt den Text beim Start aus `src/main/resources/help/en.txt` als UTF-8; `api/dto/HelpResponse` definiert das JSON-Format. Zum Aktualisieren die Textdatei bearbeiten und die Anwendung neu bauen/starten. Der Endpunkt nimmt keine Befehle entgegen; `POST /api/help` liefert `405 Method Not Allowed`.

Dies ist eine kleine Grundlage für `E13-11`, noch kein spielinterner `help`-Befehl oder Spielerleitfaden. Die neue Hilfe liegt außerhalb des Java-Codes (`E13-02`); die bestehenden Frontend-Texte sind weiterhin fest im Code hinterlegt.

## Befehle entgegennehmen

```http
POST /api/commands
Content-Type: application/json
Authorization: Bearer <token>

{"text":"go north"}
```

Der Controller validiert die Anfrage, ermittelt die Spieleridentität über `CurrentPlayerResolver` und übergibt Identität und `text` unverändert an `application/GameCommandService.submit(PlayerIdentity player, String text)`. Diese Klasse ist der Einstiegspunkt für die spätere Anbindung des Parsers und der Game Engine. HTTP-DTOs bleiben in `api/dto/`; die Anwendungsschicht verwendet keine Controller oder HTTP-Antworttypen.

Die Game Engine ist noch nicht angeschlossen. Jede gültige, authentifizierte Anfrage erhält deshalb **`501 Not Implemented`**, keine Erfolgsbestätigung oder Warteschlangenzusage:

```json
{
  "message": "Commands cannot be executed yet. The game engine is not connected."
}
```

`text` muss ein JSON-String mit mindestens einem Nicht-Leerzeichen sein und darf höchstens 1000 UTF-16-Codeeinheiten lang sein (`String.length()` in Java). Leerzeichen werden nicht entfernt; das Limit gilt für den Originaltext. Fehlende, leere, überlange oder anders typisierte Werte sowie ungültiges JSON erhalten **`400 Bad Request`** mit einer festen englischen Meldung, ohne Eingabedaten oder technische Fehlerdetails zurückzugeben. Zahlen und Wahrheitswerte werden nicht in Text umgewandelt. Andere Content-Types wie `text/plain` erhalten `415 Unsupported Media Type`.

Die Befehls- und Session-Meldungen liegen in `src/main/resources/messages.properties`; das Textlimit ist in `api/dto/CommandRequest` definiert. Der Befehlsdienst parst und speichert nichts, ruft keine KI auf und führt keine Aktion aus. Die Spieleridentität kommt ausschließlich aus der serverseitig geprüften Session. Beim späteren Engine-Anschluss muss die Ergebnis-/HTTP-Statusbehandlung ergänzt werden; Client-Text ist keine autorisierte Aktion.

Beispiel für einen späteren Frontend-Aufruf (derzeit noch nicht in die Oberfläche eingebaut):

```javascript
const response = await fetch('/api/commands', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${sessionToken}` },
  body: JSON.stringify({ text: 'go north' }),
});
const result = await response.json();
// sessionToken stammt aus POST /api/sessions; nicht im Quellcode hinterlegen.
// Auch bei 400/401/501 enthält die Antwort eine lesbare Meldung.
console.log(response.status, result.message);
```

Dies setzt nur die HTTP-Annahme von Freitext um (`E01-01`, teilweise), mit Typ-/Längenvalidierung (`NFR-06`) und verständlichen Fehlern (`NFR-10`). Die Grenze zwischen Frontend, API und späterer Spiellogik bleibt serverseitig (`E13-09`, `NFR-05`). AI-Interpretation und Spielregeln sind weiterhin offen.

## Command-Parser (erster Game-Logic-Schritt)

`command/CommandParser` übersetzt Eingaben bis 200 Zeichen in typisierte Befehle: `look` wird zu `GameCommand.Look`, erkannte Richtungen zu `GameCommand.Move`. Unterstützt werden englische Grundformen wie `go east`, `northward`, `up` und `to the left`. Unbekannte, leere oder zu lange Eingaben liefern `Optional.empty()` und ändern keinen Spielzustand. Dieser Parser führt keine Bewegung aus und ist noch nicht an einen API-Endpunkt angeschlossen.

Der Baustein adressiert den Parser-Anteil von `E01-02`, Richtungsformen aus `E01-03`, die Richtungsmenge aus `E02-03` sowie die Eingabelängenbegrenzung aus `NFR-06`. KI-Interpretation (`E01`) und Spielzustand bleiben offen.

## Tile-Bewegungsregeln

`domain/MovementRules` prüft eine einzelne Bewegung anhand einer unveränderlichen `WorldMap`: Die Verbindung in der angeforderten Himmelsrichtung muss existieren, das Ziel-Tile muss definiert und begehbar sein, darf nicht blockiert sein und darf nicht in der Menge belegter Tiles liegen. Das Ergebnis enthält entweder das Ziel-Tile samt Beschreibung oder einen eindeutigen Ablehnungsgrund. Bei Ablehnung gibt es kein Ziel-Tile; die aufrufende Anwendung muss dadurch die bisherige Spielerposition beibehalten.

Die Regeln lesen Verbindungen aus einer Weltdefinition (wie `Story/content-yaml/rooms.yaml`), laden das YAML aber noch nicht selbst. Sie verändern oder speichern keinen Spielerzustand und sind noch nicht mit `/api/commands` verdrahtet. Damit ist der reine Validierungsteil von `E02-01`–`E02-04` implementiert; Speichern und Ausgabe nach erfolgreichem Zug (`E02-05`), Spawn (`E02-06`), Import und persistente Kollisionsermittlung bleiben offen. Die Ergebnisse sind als Statuscodes modelliert; playerfreundliche Meldungen müssen in der Anwendungsschicht ergänzt werden.

## Tile-Ansicht (`look`)

`domain/TileLookRules` erstellt aus einer `WorldMap` eine schreibgeschützte Ansicht des aktuellen Tiles und seiner vier Himmelsrichtungen. Jede Richtung enthält das direkt verbundene Tile samt Beschreibung oder ist leer, wenn keine Verbindung definiert ist. Ein unbekannter aktueller Tile-Key liefert `Optional.empty()`.

Das ist eine Grundlage für `look` und deckt die Tile-/Richtungsinformation aus `E04-04` sowie teilweise `E13-05` ab. Raumdetails, Objekte, NPCs, Spielersichtbarkeit und eine Textformatierung für die Oberfläche fehlen noch. Die Regel ist nicht an den Command-Parser, `/api/commands` oder ein persistentes Spielerprofil angeschlossen.

## Tests und Build

```bash
./mvnw verify                 # Windows PowerShell: .\mvnw.cmd verify
```

Führt alle Tests aus und baut das ausführbare JAR nach `target/app.jar`.
Starten mit `java -jar target/app.jar` und denselben Datenbank-Umgebungsvariablen wie oben.

Die Anwendungstests verwenden Testcontainers mit echten, kurzlebigen `postgres:17-alpine`-Containern. Eine laufende Docker-Engine ist erforderlich; fehlendes Docker führt zu einem Testfehler, nicht zu übersprungenen Datenbanktests. Lokale/Compose-Datenbanken und deren Volumes werden dabei nicht verwendet. Die Tests prüfen Verbindung und Readiness, Fehler bei falschen Zugangsdaten sowie einmalige Testmigrationen und Datenerhalt nach vollständigem Schließen und Neustarten des Spring-Kontexts (`E11-03` / `E12-01`, Infrastrukturgrundlage). Testcontainers entfernt die Testcontainer nach dem Lauf. CI kann weiterhin `./mvnw -B verify` auf einem Docker-fähigen Runner ausführen.

Session verification commands (from `Backend/`; replace `./mvnw` with `.\mvnw.cmd` in PowerShell):

```bash
./mvnw -B verify
# Explicit subset when Docker is unavailable; does NOT verify database persistence:
./mvnw -B '-Dtest=!TextadventureApplicationTests,!JdbcPlayerSessionStoreTest' test
# PostgreSQL startup + session persistence/restart tests (Docker required):
./mvnw -B -Dtest=TextadventureApplicationTests,JdbcPlayerSessionStoreTest test
```

`PlayerSessionServiceTest` and `SessionControllerTest` cover creation, name types/lengths, canonical token validation, missing/invalid/duplicate credentials, exact expiry with injected clock, reconnect, revocation, same-name player isolation, client ID spoofing, no-store/secret redaction, no cookie/query/body authentication and denied cross-origin preflight. `PlayerSessionConfigurationTest` checks lifetime binding, startup rejection of invalid configuration and clock replacement. `CommandControllerTest` keeps the unchanged-text/validation contract with a resolved identity; API help also advertises the session workflow. `JdbcPlayerSessionStoreTest` uses production V1 and real PostgreSQL for atomic rollback, constraints, isolation, SHA-256-only storage, reconnect after complete context restart, persisted revocation and restart at expiry. These verify identity recovery, not gameplay position/inventory recovery (`E11-05` remains partial). Full verification must not silently skip PostgreSQL tests.

Die MVC-Tests für `/api/hello`, `/api/help` und `/api/commands` benötigen selbst keine Datenbank. Sie prüfen die echte Verdrahtung von Hilfe-Controller, Service und Textressource einschließlich JSON-Antwort und Ablehnung von POST. Für `/api/commands` prüfen sie die unveränderte Weitergabe an den echten Dienst, die 501-Antwort, Unicode, das Längenlimit (1000/1001), ungültiges JSON, fehlende/leere Werte, falsche Typen und Content-Types. Abgewiesene Eingaben dürfen den Dienst nicht erreichen.

Unit-Tests decken jetzt Parser-Aliase und Längengrenzen (`E01-02`/`E01-03`, `NFR-06`), alle vier Bewegungsrichtungen sowie fehlende, nicht begehbare, blockierte und belegte Ziele (`E02-03`/`E02-04`/`E17-03`) und Tile-Ansichten mit und ohne Nachbarn (`E04-04`) ab. Tests für persistente Spielzustände und KI bleiben offen (`E17`).

## Aufbau

```
src/main/java/at/htl/textadventure/
├── TextadventureApplication.java   Einstiegspunkt
├── api/                            REST-Controller (alle unter /api/...)
│   ├── HelloController.java         Bestehender Verbindungstest
│   ├── HelpController.java          API-Hilfe
│   ├── CommandController.java       HTTP-Annahme und Validierung von Befehlstext
│   ├── SessionController.java       Spieleridentität anlegen, fortsetzen, widerrufen
│   ├── session/                     CurrentPlayerResolver, Fehler- und Cache-Schutz
│   └── dto/                        HTTP-Anfrage- und Antwortformate
│       ├── HelpResponse.java
│       ├── CommandRequest.java
│       └── CommandResponse.java
├── application/
│   ├── HelpService.java            Laden und Bereitstellen der Hilfe
│   ├── GameCommandService.java     Einstiegspunkt für die spätere Engine-Anbindung
│   └── session/                    Session-Dienst und Persistence-Port
├── config/                         Session-Laufzeit und injizierbare UTC-Clock
├── persistence/                    JDBC-Adapter für Spieleridentitäten/Sessions
├── command/                         Typisierte Befehle und deterministischer Parser
│   ├── CommandParser.java
│   └── GameCommand.java
└── domain/                          Tile-Weltmodell, Bewegungs- und Ansichtsregeln
    ├── player/PlayerIdentity.java   Stabile serverseitige UUID und Anzeigename
    ├── Direction.java
    ├── DirectionalTile.java
    ├── MovementResult.java
    ├── MovementRules.java
    ├── Tile.java
    ├── TileConnection.java
    ├── TileLookResult.java
    ├── TileLookRules.java
    └── WorldMap.java
src/main/resources/
├── application.properties          Konfiguration
├── messages.properties             Englische Befehlsmeldungen
├── db/migration/                   V1: abgestimmte Spieleridentitäten und Sessions
└── help/en.txt                     Englischer Hilfetext
src/test/java/...                   Tests
src/test/resources/db/test-migration/  Ausschließlich Testmigrationen
```

Der Parser und die Tile-Regeln sind noch nicht an die API angeschlossen. Persistente Identitäten/Sessions und die Request-Zuordnung sind implementiert; YAML-Import, die Integration der Tile-Regeln in einen persistenten Spielablauf (`E02-05`–`E02-06`), Spielzeit (`E08`), KI (`E01`/`E14`), Echtzeit-Multiplayer/Push und persistenter Gameplay-Zustand (`E10`–`E12`) bleiben offen. Weitere Spieltabellen folgen dem mit den zuständigen Teams abgestimmten Datenmodell. Es werden keine Spielerzustände im Speicher simuliert.

## Konventionen

- Alle Endpunkte liegen unter `/api/...`.
- `server.shutdown=graceful` ist aktiv: Laufende Anfragen werden beim Herunterfahren noch fertig bearbeitet.
  Das ist die Voraussetzung für Updates ohne Ausfall (z. B. später in Kubernetes).
