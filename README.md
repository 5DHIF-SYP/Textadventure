# Textadventure Backend

Game Logic, REST-API und KI-Anbindung für das Textadventure.
Java 21 + Spring Boot, gebaut mit Maven.

## Voraussetzungen

- Java (JDK) 21
- Maven 3.9 oder neuer (oder über IntelliJ)

## Starten

```bash
mvn spring-boot:run
```

Das Backend läuft dann auf http://localhost:8080.

- http://localhost:8080/api/hello – Test-Endpunkt
- http://localhost:8080/actuator/health – Health-Check (inkl. `/liveness` und `/readiness`)

## Tests und Build

```bash
mvn verify
```

Führt alle Tests aus und baut das ausführbare JAR nach `target/app.jar`.
Starten mit `java -jar target/app.jar`.

## Aufbau

```
src/main/java/at/htl/textadventure/
├── TextadventureApplication.java   Einstiegspunkt
└── api/                            REST-Controller (alle unter /api/...)
src/main/resources/
└── application.properties          Konfiguration
src/test/java/...                   Tests
```

## Konventionen

- Alle Endpunkte liegen unter `/api/...`.
- `server.shutdown=graceful` ist aktiv: Laufende Anfragen werden beim Herunterfahren noch fertig bearbeitet.
  Das ist die Voraussetzung für Updates ohne Ausfall (z. B. später in Kubernetes).
