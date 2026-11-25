# Textadventure Backend

REST-API-Grundstruktur mit PostgreSQL/JDBC-Anbindung, Flyway, einem deterministischen Parser für `look` und Bewegungsrichtungen sowie reinen Tile-Bewegungsregeln. Die Ausführung von Spielbefehlen über die API, persistente Spielzustände, Spieltabellen und KI sind noch nicht implementiert.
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
- `POST http://localhost:8080/api/commands` – Befehlstext an die Anwendungsschicht übergeben
- http://localhost:8080/actuator/health – Health-Check (inkl. `/liveness` und `/readiness`)

Der Backend-Start benötigt jetzt eine erreichbare PostgreSQL-Datenbank mit gültigen Zugangsdaten. Die bestehenden API-Antworten und der Frontend-Aufruf von `/api/hello` bleiben gleich. `/actuator/health/readiness` berücksichtigt die Datenbankverbindung; Liveness prüft weiterhin nur den Prozesszustand. Health-Details und Zugangsdaten werden nicht öffentlich ausgegeben.

## Datenbank und Migrationen

Spring Boot konfiguriert den JDBC-Verbindungspool und führt Flyway vor erfolgreichem Start aus. Falsche Zugangsdaten, Verbindungs- oder Migrationsfehler verhindern den Start. Damit wird die Infrastruktur für `E12-01` / `E12-04` vorbereitet; persistente Spielzustände sind noch nicht implementiert.

Produktionsmigrationen gehören nach `src/main/resources/db/migration/`, benannt z. B. `V1__create_agreed_schema.sql`. Das Verzeichnis ist aktuell bewusst leer: zuerst mit DB-/Game-Logic-Team das Datenmodell einschließlich UML/ER-Dokumentation (`E12-03`) abstimmen. Es gibt keine Spieltabellen, JPA-Entities oder Startup-Seeds. Flyway darf seine eigene `flyway_schema_history`-Tabelle verwalten.

Flyway validiert bereits ausgeführte Migrationen; später stets eine neue Versionsdatei ergänzen, keine angewendete Datei ändern. `clean` ist deaktiviert, automatisches Baseline-Anlegen ebenfalls. Ein bereits befülltes Schema ohne Flyway-Historie benötigt eine ausdrücklich abgestimmte Übernahme; es wird nicht stillschweigend als migriert angenommen. Spring-SQL-Initialisierung ist deaktiviert. Es werden beim Start keine bestehenden Daten zurückgesetzt oder gelöscht (`E11`, Grundlage).

Die Testmigration unter `src/test/resources/db/test-migration/` erstellt ausschließlich eine Testtabelle. Sie ist nicht Teil des Laufzeit-JARs und wird von der Anwendungskonfiguration nicht geladen.

## API-Hilfe

```http
GET /api/help
Accept: application/json
```

Antwort (`200 OK`):

```json
{
  "message": "Welcome to Textadventure.\n\nAvailable requests:\nGET /api/hello - Check the backend connection.\nGET /api/help - Read this help.\nPOST /api/commands - Submit command text (execution is not implemented).\n\nGameplay commands are not available yet."
}
```

PowerShell: `Invoke-RestMethod http://localhost:8080/api/help`

Der Controller bildet nur die HTTP-Antwort ab. `application/HelpService` lädt den Text beim Start aus `src/main/resources/help/en.txt` als UTF-8; `api/dto/HelpResponse` definiert das JSON-Format. Zum Aktualisieren die Textdatei bearbeiten und die Anwendung neu bauen/starten. Der Endpunkt nimmt keine Befehle entgegen; `POST /api/help` liefert `405 Method Not Allowed`.

Dies ist eine kleine Grundlage für `E13-11`, noch kein spielinterner `help`-Befehl oder Spielerleitfaden. Die neue Hilfe liegt außerhalb des Java-Codes (`E13-02`); die bestehenden Frontend-Texte sind weiterhin fest im Code hinterlegt.

## Befehle entgegennehmen

```http
POST /api/commands
Content-Type: application/json

{"text":"go north"}
```

Der Controller validiert die Anfrage und übergibt `text` unverändert an `application/GameCommandService.submit(String text)`. Diese Klasse ist der Einstiegspunkt für die spätere Anbindung des Parsers und der Game Engine. HTTP-DTOs bleiben in `api/dto/`; die Anwendungsschicht verwendet keine Controller oder HTTP-Antworttypen.

Die Game Engine ist noch nicht angeschlossen. Jede gültige Anfrage erhält deshalb **`501 Not Implemented`**, keine Erfolgsbestätigung oder Warteschlangenzusage:

```json
{
  "message": "Commands cannot be executed yet. The game engine is not connected."
}
```

`text` muss ein JSON-String mit mindestens einem Nicht-Leerzeichen sein und darf höchstens 1000 UTF-16-Codeeinheiten lang sein (`String.length()` in Java). Leerzeichen werden nicht entfernt; das Limit gilt für den Originaltext. Fehlende, leere, überlange oder anders typisierte Werte sowie ungültiges JSON erhalten **`400 Bad Request`** mit einer festen englischen Meldung, ohne Eingabedaten oder technische Fehlerdetails zurückzugeben. Zahlen und Wahrheitswerte werden nicht in Text umgewandelt. Andere Content-Types wie `text/plain` erhalten `415 Unsupported Media Type`.

Die beiden Befehlsmeldungen liegen in `src/main/resources/messages.properties`; das Limit ist in `api/dto/CommandRequest` definiert. Der Dienst parst und speichert nichts, ruft keine KI auf und führt keine Aktion aus. Es gibt noch keine Spieler-/Session-Zuordnung. Beim späteren Engine-Anschluss müssen Ergebnis-/HTTP-Statusbehandlung und serverseitige Spieleridentität ergänzt werden; Client-Text ist keine autorisierte Aktion.

Beispiel für einen späteren Frontend-Aufruf (derzeit noch nicht in die Oberfläche eingebaut):

```javascript
const response = await fetch('/api/commands', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ text: 'go north' }),
});
const result = await response.json();
// Auch bei 400/501 enthält die Antwort eine lesbare Meldung.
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
│   └── dto/                        HTTP-Anfrage- und Antwortformate
│       ├── HelpResponse.java
│       ├── CommandRequest.java
│       └── CommandResponse.java
├── application/
│   ├── HelpService.java            Laden und Bereitstellen der Hilfe
│   └── GameCommandService.java     Einstiegspunkt für die spätere Engine-Anbindung
├── command/                         Typisierte Befehle und deterministischer Parser
│   ├── CommandParser.java
│   └── GameCommand.java
└── domain/                          Tile-Weltmodell, Bewegungs- und Ansichtsregeln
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
├── db/migration/                   Ort für spätere, abgestimmte SQL-Migrationen
└── help/en.txt                     Englischer Hilfetext
src/test/java/...                   Tests
src/test/resources/db/test-migration/  Ausschließlich Testmigrationen
```

Weitere Pakete wie `persistence/` werden erst mit tatsächlichem Verhalten ergänzt. Der Parser und die Tile-Regeln sind noch nicht an die API angeschlossen. YAML-Import, die Integration der Tile-Regeln in einen persistenten Spielablauf (`E02-05`–`E02-06`), Spielzeit (`E08`), KI (`E01`/`E14`), Multiplayer und persistenter Spielzustand (`E10`–`E12`) bleiben offen. PostgreSQL/JDBC und Flyway sind jetzt angebunden; die Spieltabellen folgen dem abgestimmten Datenmodell. Es werden keine Spielerzustände im Speicher simuliert.

## Konventionen

- Alle Endpunkte liegen unter `/api/...`.
- `server.shutdown=graceful` ist aktiv: Laufende Anfragen werden beim Herunterfahren noch fertig bearbeitet.
  Das ist die Voraussetzung für Updates ohne Ausfall (z. B. später in Kubernetes).
