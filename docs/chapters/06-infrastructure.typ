#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *
#import "../diagrams/build-pipeline.typ": build-pipeline

= Infrastruktur, Build & Deployment <kap-infra>

#intro(
  audience: ("Betrieb", "DevOps", "Entwickler"),
  lead: [Ein Befehl startet die gesamte Umgebung. GitHub Actions baut und testet jede Änderung an `main`, erzeugt ein Container-Image und legt ein Release an. Konfiguration und Geheimnisse kommen ausschließlich aus der Umgebung.],
  topics: ([Systemvoraussetzungen], [Lokale Einrichtung], [Build-Pipeline], [Branching, Releases, Versionen], [Auslieferung], [Konfiguration], [Betrieb]),
)

== Systemvoraussetzungen

Die Versionen in @tab-versions liest ein Generator direkt aus den Build-Dateien. Die Tabelle ist damit immer auf dem Stand des Repositorys.

#figure(
  caption: [Exakte Versionen aus `pom.xml`, `package.json`, Workflow und Dockerfiles],
  table(
    columns: (1fr, 34mm, 1fr),
    table.header[Werkzeug][Version][Quelle],
    ..versions.map(r => (r.tool, raw(r.version), text(size: 8pt, fill: slate, raw(r.source)))).flatten(),
    [Docker Compose], [v2], text(size: 8pt, fill: slate)[`compose.yaml`],
  ),
) <tab-versions>

Maven muss nicht installiert sein; der Wrapper lädt die passende Version beim ersten Aufruf.

== Lokale Einrichtung

Die Schritte gelten für macOS und Linux. Unter Windows ersetzt `.\mvnw.cmd` den Aufruf `./mvnw`.

+ Repository klonen und in den Ordner wechseln.
  #shell[```
  git clone https://github.com/5DHIF-SYP/Textadventure.git
  cd Textadventure
  ```]
+ Backend starten. Es läuft danach auf Port 8080.
  #shell[```
  cd Backend && ./mvnw spring-boot:run
  ```]
+ In einem zweiten Terminal das Frontend starten. Vite läuft auf Port 5173 und leitet `/api` an das Backend weiter.
  #shell[```
  cd Frontend && npm ci && npm run dev
  ```]
+ Alternativ Backend und Datenbank gemeinsam in Containern starten.
  #shell[```
  cd Backend && docker compose up --build
  ```]
+ Den Health-Check prüfen.
  #shell[```
  curl http://localhost:8080/actuator/health
  ```]

== Build-Pipeline

Zwei Workflows laufen nebeneinander. Der Anwendungs-Workflow prüft und veröffentlicht das Spiel; der Doku-Workflow baut dieses PDF (@fig-pipeline). @lst-ci zeigt die Prüfschritte vor dem Image-Build.

#figure(build-pipeline(), kind: image, supplement: [Abb.],
  caption: [Anwendung und Dokumentation haben getrennte Pipelines und getrennte Releases],
) <fig-pipeline>

#listing(".github/workflows/release.yml", from: 38, to: 49, caption: [Backend-Tests und Frontend-Prüfung laufen vor jedem Image-Build]) <lst-ci>

== Branching, Releases, Versionen

#table(
  columns: (34mm, 1fr),
  table.header[Thema][Regel],
  [Branches], [Arbeit auf Feature-Branches; Integration per Pull Request nach `main`.],
  [Prüfung], [Jeder Pull Request auf `main` durchläuft Backend-Tests sowie Frontend-Lint und -Build.],
  [Versionsschema], [SemVer mit Tags `vMAJOR.MINOR.PATCH`. Der Workflow erhöht bei jedem Push auf `main` die Patch-Version.],
  [Release], [Ein GitHub Release mit automatisch erzeugten Änderungsnotizen und dem Image-Tag.],
  [Dokumentation], [Eigene Versionen mit Tags `docs-vMAJOR.MINOR.PATCH`, unabhängig von der Anwendung.],
)

@lst-version zeigt, wie der Workflow die nächste Version bestimmt.

#listing(".github/workflows/release.yml", from: 51, to: 63, caption: [Die nächste Version ergibt sich aus dem letzten Tag]) <lst-version>

== Auslieferung

Die Anwendung wird als Container ausgeliefert. Das Release-Image liegt in der GitHub Container Registry unter `ghcr.io/5dhif-syp/textadventure` mit drei Tags: Version, Commit-SHA und `latest`.

Im Betrieb laufen Frontend, Backend und Datenbank in getrennten Containern (#req("E15-01")). @fig-deployment zeigt die Verteilung; nginx leitet API-Aufrufe weiter (@lst-nginx). Die Daten liegen in einem persistenten Volume (#req("E15-04")); abgestürzte Container starten automatisch neu (#req("E15-05")).

#diagram("deployment", width: 100%,
  caption: [Drei Container auf einem Docker-Host; nur das Backend spricht mit Datenbank und KI],
  alt: "Deployment: Der Browser spricht HTTP mit dem frontend-Container (nginx). Dieser leitet /api an den backend-Container weiter. Das Backend nutzt den db-Container mit PostgreSQL 17 und dem Volume db-data sowie die externe Schul-KI. Umgebungsvariablen und Secrets konfigurieren das Backend.") <fig-deployment>

#listing("Frontend/nginx/default.conf.template", from: 10, to: 17, caption: [nginx leitet `/api` an das Backend weiter]) <lst-nginx>

== Konfiguration

Alle Parameter kommen aus Dateien im Repository oder aus Umgebungsvariablen (#req("E15-03")). Die vollständige Referenz steht im Anhang (@app-config); @tab-config-short zeigt die wichtigsten.

#let key-rows = config-rows.filter(r => r.key in ("server.port", "SPRING_DATASOURCE_URL", "SPRING_DATASOURCE_PASSWORD", "BACKEND_URL", "gameTime.realSecondsPerGameMinute", "startTileKey", "management.endpoints.web.exposure.include"))
#figure(
  caption: [Zentrale Parameter mit Standardwert und Zweck],
  table(
    columns: (1.25fr, 0.9fr, 18mm, 1.3fr),
    table.header[Parameter][Standard][Typ][Zweck],
    ..key-rows.map(r => (raw(r.key), raw(r.default), r.type, r.purpose)).flatten(),
  ),
) <tab-config-short>

#warning(title: [Geheimnisse])[Passwörter und API-Schlüssel gehören nie in den Code. Die Compose-Datei für die lokale Entwicklung enthält Standardwerte nur für den eigenen Rechner.]

== Betrieb

#table(
  columns: (34mm, 1fr),
  table.header[Thema][Umsetzung],
  [Health-Checks], [Spring Boot Actuator stellt `/actuator/health` mit Liveness und Readiness bereit; die Datenbank meldet sich über `pg_isready`.],
  [Herunterfahren], [`server.shutdown=graceful` beendet laufende Anfragen; die Frist beträgt 20 s.],
  [Logging], [Container schreiben auf die Standardausgabe (#req("E15-07")). Eingabe, erkannte Aktion und Ergebnis werden mit Zeitstempel und ohne Geheimnisse protokolliert (#req("NFR-12")).],
  [Wiederanlauf], [Restart-Policy für alle Container; der Dienst ist nach einem Absturz in unter 60 s wieder erreichbar (#req("NFR-04")).],
  [Backups], [Die Datenbank wird regelmäßig gesichert (#req("E11-06")).],
  [Ressourcen], [Die JVM nutzt höchstens 75 % des Container-Speichers; das Backend läuft nicht als root.],
)

#summary(
  [Ein Befehl startet die Umgebung; Maven und Node-Abhängigkeiten sind versioniert.],
  [Jede Änderung an `main` wird gebaut, getestet und als Image veröffentlicht.],
  [SemVer-Tags für die Anwendung, eigene `docs-v*`-Tags für die Dokumentation.],
  [Getrennte Container, persistentes Volume, Restart-Policy, Health-Checks.],
  [Konfiguration und Geheimnisse kommen aus der Umgebung.],
)
