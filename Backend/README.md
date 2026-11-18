# Textadventure Backend

Grundstruktur der REST-API für das Textadventure. Spiellogik, Datenbankanbindung und KI sind noch nicht implementiert.
Java 21 + Spring Boot, gebaut mit Maven.

## Voraussetzungen

- Java (JDK) 21
- Maven muss **nicht** installiert sein: Der Maven Wrapper (`mvnw` / `mvnw.cmd`) lädt die passende Version beim ersten Aufruf selbst herunter.

## Starten

```bash
./mvnw spring-boot:run        # macOS / Linux / Git Bash
.\mvnw.cmd spring-boot:run    # Windows PowerShell
```

Das Backend läuft dann auf http://localhost:8080.

- http://localhost:8080/api/hello – Test-Endpunkt
- http://localhost:8080/api/help – Lese-Endpunkt mit englischer API-Hilfe
- http://localhost:8080/actuator/health – Health-Check (inkl. `/liveness` und `/readiness`)

Für diese Endpunkte wird keine Datenbank benötigt. Der bestehende Frontend-Aufruf von `/api/hello` funktioniert weiterhin.

## API-Hilfe

```http
GET /api/help
Accept: application/json
```

Antwort (`200 OK`):

```json
{
  "message": "Welcome to Textadventure.\n\nAvailable requests:\nGET /api/hello - Check the backend connection.\nGET /api/help - Read this help.\n\nGameplay commands are not available yet."
}
```

PowerShell: `Invoke-RestMethod http://localhost:8080/api/help`

Der Controller bildet nur die HTTP-Antwort ab. `application/HelpService` lädt den Text beim Start aus `src/main/resources/help/en.txt` als UTF-8; `api/dto/HelpResponse` definiert das JSON-Format. Zum Aktualisieren die Textdatei bearbeiten und die Anwendung neu bauen/starten. Der Endpunkt nimmt keine Befehle entgegen; `POST /api/help` liefert `405 Method Not Allowed`.

Dies ist eine kleine Grundlage für `E13-11`, noch kein spielinterner `help`-Befehl oder Spielerleitfaden. Die neue Hilfe liegt außerhalb des Java-Codes (`E13-02`); die bestehenden Frontend-Texte sind weiterhin fest im Code hinterlegt.

## Tests und Build

```bash
./mvnw verify                 # Windows PowerShell: .\mvnw.cmd verify
```

Führt alle Tests aus und baut das ausführbare JAR nach `target/app.jar`.
Starten mit `java -jar target/app.jar`.

Die Tests prüfen den Anwendungsstart, `/api/hello` und die echte Verdrahtung von Hilfe-Controller, Service und Textressource einschließlich JSON-Antwort und Ablehnung von POST. Tests für Spiellogik, Persistenz und KI folgen mit deren Implementierung (`E17`).

## Aufbau

```
src/main/java/at/htl/textadventure/
├── TextadventureApplication.java   Einstiegspunkt
├── api/                            REST-Controller (alle unter /api/...)
│   ├── HelloController.java         Bestehender Verbindungstest
│   ├── HelpController.java          API-Hilfe
│   └── dto/HelpResponse.java        HTTP-Antwortformat
└── application/HelpService.java     Laden und Bereitstellen der Hilfe
src/main/resources/
├── application.properties          Konfiguration
└── help/en.txt                     Englischer Hilfetext
src/test/java/...                   Tests
```

Weitere Pakete wie `domain/`, `command/` und `persistence/` werden erst mit tatsächlichem Verhalten ergänzt. PostgreSQL/Flyway, YAML-Import, Tile-Bewegung (`E02`), Spielzeit (`E08`), KI (`E01`/`E14`), Multiplayer und persistenter Zustand (`E10`–`E12`) bleiben offen. Es werden keine Welt- oder Spielerzustände im Speicher simuliert.

## Konventionen

- Alle Endpunkte liegen unter `/api/...`.
- `server.shutdown=graceful` ist aktiv: Laufende Anfragen werden beim Herunterfahren noch fertig bearbeitet.
  Das ist die Voraussetzung für Updates ohne Ausfall (z. B. später in Kubernetes).
