#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *
#import "../diagrams/build-pipeline.typ": build-pipeline
#import "../diagrams/deployment.typ": deployment

= Infrastruktur, Build & Deployment <kap-infra>

#let ops = containers.filter(c => c.compose == "compose.yaml")
#let dev = containers.filter(c => c.compose != "compose.yaml")
#let frontend-port = ops.find(c => c.service == "frontend").ports.first().split(":").first().trim("\"")

#intro(
  audience: ("Betrieb", "DevOps", "Entwickler"),
  lead: [Das Spiel läuft in #ops.len() Containern, die ein Befehl startet. GitHub Actions testet jede Änderung an `main`, baut die Images und veröffentlicht sie in der GitHub Container Registry. Konfiguration und Geheimnisse kommen aus der Umgebung.],
  topics: ([Systemvoraussetzungen], [Container im Betrieb], [Inbetriebnahme], [Update, Rollback, Backup], [Lokale Entwicklung], [Build-Pipeline und Images], [Konfiguration]),
)

== Systemvoraussetzungen

Die Versionen in @tab-versions liest ein Generator direkt aus `pom.xml`, `package.json`, dem Workflow, den Dockerfiles und den Compose-Dateien.

#figure(
  caption: [Versionen von Laufzeit, Werkzeugen und Basis-Images],
  table(
    columns: (1fr, 34mm, 1fr),
    table.header[Werkzeug][Version][Quelle],
    ..versions.map(r => (r.tool, raw(r.version), text(size: 8pt, fill: slate, raw(r.source)))).flatten(),
  ),
) <tab-versions>

Für den Betrieb genügen Docker und Docker Compose v2. Für die Entwicklung kommen JDK 21 und Node.js dazu; Maven lädt der Wrapper beim ersten Aufruf selbst.

== Container im Betrieb

Die Datei `compose.yaml` im Wurzelverzeichnis beschreibt den Betrieb. Sie startet fertige Images aus der GitHub Container Registry und baut nichts lokal. @fig-deployment zeigt die Verteilung, @tab-containers die Einstellungen der Container.

#figure(deployment(port: frontend-port), kind: image, supplement: [Abb.],
  caption: [Drei Container auf einem Docker-Host; nur das Frontend ist von außen erreichbar],
) <fig-deployment>

#figure(
  caption: [Container aus `compose.yaml`, generiert],
  table(
    columns: (22mm, 1.25fr, 1fr, 1fr),
    table.header[Service][Image][Ports und Volumes][Start und Prüfung],
    ..ops.map(c => (
      text(weight: 600, c.service),
      text(font: font-mono, size: 7.6pt, c.image.replace("ghcr.io/", "ghcr.io/\u{200B}")),
      text(size: 8.2pt, (c.ports.map(p => [Port #raw(p)]) + c.volumes.map(v => raw(v))).join(linebreak())),
      text(size: 8.2pt, (
        (if c.depends_on.len() > 0 { ([nach #c.depends_on.join(", ")],) } else { () })
        + (if c.healthcheck != "" { ([Healthcheck #raw(c.healthcheck)],) } else { () })
        + ([Restart #raw(c.restart)],)
      ).join(linebreak())),
    )).flatten(),
  ),
) <tab-containers>

Von außen ist nur Port #raw(frontend-port) erreichbar. Das Frontend liefert die Oberfläche aus und leitet `/api/` an den Backend-Container weiter. Backend und Datenbank sind nur im internen Netz von Compose erreichbar. Die Daten liegen im benannten Volume `database-data` (#req("E15-04")). Das Backend liest die Spielinhalte aus dem Ordner `Story/content-yaml`, der schreibgeschützt eingebunden wird; der Betrieb braucht deshalb einen Checkout des Repositorys.

== Inbetriebnahme

Die Schritte gelten für einen Docker-Host mit einem Checkout des Repositorys.

+ Zugangsdaten der Datenbank festlegen. Compose verlangt beide Werte und bricht ab, wenn einer fehlt. Am einfachsten steht beides in einer Datei `.env` im Wurzelverzeichnis, die nicht committet wird.
  #shell[```
  SPRING_DATASOURCE_USERNAME=textadventure
  SPRING_DATASOURCE_PASSWORD=<sicheres Passwort>
  ```]
+ Falls die Images nicht öffentlich sind, bei der Registry anmelden (Token mit `read:packages`).
  #shell[```
  docker login ghcr.io
  ```]
+ Images laden und starten. Die Datenbank startet zuerst; das Backend wartet auf ihren Healthcheck, führt die Flyway-Migrationen aus und importiert die Inhalte.
  #shell[```
  docker compose pull
  docker compose up -d
  ```]
+ Status und Logs prüfen.
  #shell[```
  docker compose ps
  docker compose logs -f backend
  ```]

Das Spiel ist danach unter `http://<host>:`#raw(frontend-port) erreichbar. Optionale Einstellungen der Spieluhr (`GAME_CLOCK_*`) stehen in @app-config.

== Update, Rollback, Backup

#table(
  columns: (28mm, 1fr),
  table.header[Aufgabe][Vorgehen],
  [Update], [`docker compose pull` und `docker compose up -d`. Neue Flyway-Migrationen laufen beim Start automatisch; bestehende Daten bleiben erhalten.],
  [Rollback], [In `compose.yaml` statt `latest` eine feste Version eintragen, etwa #raw("backend:" + ci-jobs.latest_tag.trim("v")), und erneut starten. Eine bereits angewendete Migration wird dabei nicht zurückgenommen.],
  [Backup], [`docker compose exec database pg_dump -U "$SPRING_DATASOURCE_USERNAME" textadventure > backup.sql`],
  [Restore], [`docker compose exec -T database psql -U "$SPRING_DATASOURCE_USERNAME" textadventure < backup.sql`],
  [Logs], [`docker compose logs` zeigt die Ausgabe aller Container; die Anwendungen schreiben auf die Standardausgabe.],
  [Stoppen], [`docker compose down` stoppt die Container. Die Daten bleiben im Volume.],
)

#warning(title: [Datenverlust])[`docker compose down -v` löscht auch das Volume `database-data` und damit alle Spielstände.]

== Lokale Entwicklung

Für die Entwicklung gibt es eine eigene Compose-Datei, `Backend/docker-compose.yml` (@tab-containers-dev). Sie baut das Backend aus dem Quellcode und startet PostgreSQL dazu.

+ `Backend/.env.example` nach `Backend/.env` kopieren und `POSTGRES_PASSWORD` setzen.
+ Backend und Datenbank starten. Das Backend ist danach auf Port 8080 erreichbar, die Datenbank lokal auf Port 5432.
  #shell[```
  cd Backend && docker compose up --build
  ```]
+ In einem zweiten Terminal das Frontend starten. Vite läuft auf Port 5173 und leitet `/api` an das Backend weiter.
  #shell[```
  cd Frontend && npm ci && npm run dev
  ```]

Wer das Backend ohne Container startet, etwa mit `./mvnw spring-boot:run`, braucht eine erreichbare PostgreSQL-Datenbank und setzt `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` und `SPRING_DATASOURCE_PASSWORD` in der Umgebung.

#figure(
  caption: [Container aus `Backend/docker-compose.yml`, generiert],
  table(
    columns: (22mm, 1fr, 1.2fr),
    table.header[Service][Image][Ports und Volumes],
    ..dev.map(c => (
      text(weight: 600, c.service),
      text(font: font-mono, size: 7.6pt, c.image),
      text(size: 8.2pt, (c.ports.map(p => [Port #raw(p)]) + c.volumes.map(v => raw(v))).join(linebreak())),
    )).flatten(),
  ),
) <tab-containers-dev>

== Build-Pipeline und Images

Zwei Workflows laufen unabhängig voneinander (@fig-pipeline). Der Anwendungs-Workflow testet bei jedem Pull Request und Push auf `main`; nur ein Push veröffentlicht Images und legt ein Release an. Der Doku-Workflow läuft nur, wenn ihn jemand von Hand startet.

#figure(build-pipeline(ci-jobs), kind: image, supplement: [Abb.],
  caption: [Tests und Versionsbestimmung laufen parallel; danach entstehen die Images und das Release],
) <fig-pipeline>

#let image-jobs = ci-jobs.jobs.find(j => j.name == "images")
#table(
  columns: (34mm, 1fr),
  table.header[Thema][Regel],
  [Images], [#image-jobs.matrix.map(m => raw("ghcr.io/5dhif-syp/textadventure/" + m)).join(linebreak())],
  [Tags], [Version ohne „v“ (zuletzt #raw(ci-jobs.latest_tag.trim("v"))), Commit als `sha-<kurz>` und `latest`.],
  [Versionsschema], [SemVer mit Git-Tags `vMAJOR.MINOR.PATCH`. Jeder Push auf `main` erhöht die Patch-Version.],
  [Release], [GitHub Release mit Änderungsnotizen und den `docker pull`-Befehlen für alle Images.],
  [Pull Requests], [Tests sowie Images bauen, aber nichts veröffentlichen.],
  [Branches], [Arbeit auf Feature-Branches; Integration per Pull Request nach `main`.],
  [Dokumentation], [Eigene Versionen mit Tags `docs-vMAJOR.MINOR.PATCH`, unabhängig von der Anwendung.],
)

#listing(".github/workflows/release.yml", from: "Image-Namen und nächste Version", to: "RANGE=\"${LAST}..HEAD\"", after: 1, caption: [Die nächste Version ergibt sich aus dem letzten Tag]) <lst-version>

@lst-version zeigt, wie der Workflow die nächste Version bestimmt.

== Konfiguration

Alle Parameter kommen aus `application.properties`, den Compose-Dateien oder Umgebungsvariablen (#req("E15-03")). @tab-config-short zeigt die wichtigsten; die vollständige Referenz steht in @app-config.

#let key-rows = config-rows.filter(r => r.key in ("server.port", "SPRING_DATASOURCE_URL", "SPRING_DATASOURCE_USERNAME", "SPRING_DATASOURCE_PASSWORD", "APP_WORLD_CONTENT_PATH", "game.clock.real-day-duration", "app.sessions.ttl", "management.endpoints.web.exposure.include"))
#figure(
  caption: [Zentrale Parameter mit Standardwert und Zweck],
  table(
    columns: (1.3fr, 0.9fr, 18mm, 1.3fr),
    table.header[Parameter][Standard][Typ][Zweck],
    ..key-rows.map(r => (
      [#raw(r.key)#if r.env != "" [ \ #text(size: 7.5pt, fill: slate)[#raw(r.env)]]],
      raw(r.default), r.type, r.purpose,
    )).flatten(),
  ),
) <tab-config-short>

#warning(title: [Geheimnisse])[Passwörter und API-Schlüssel gehören nie ins Repository. Die Dateien `.env` und `Backend/.env` sind von Git ausgeschlossen.]

Das Backend meldet seinen Zustand über `/actuator/health` mit Liveness und Readiness; die Readiness schließt die Datenbank ein. Beim Herunterfahren beendet es laufende Anfragen innerhalb von 20 s (`server.shutdown=graceful`).

#summary(
  [#ops.len() Container aus fertigen Images, gestartet mit `docker compose up -d`; nur das Frontend ist von außen erreichbar.],
  [Spielstände liegen im Volume `database-data`; Backup und Restore laufen über `pg_dump` und `psql`.],
  [Jede Änderung an `main` wird getestet, als Image veröffentlicht und als Release versioniert.],
  [Konfiguration und Geheimnisse kommen aus der Umgebung.],
)
