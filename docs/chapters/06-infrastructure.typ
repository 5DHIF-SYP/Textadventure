#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *
#import "../diagrams/build-pipeline.typ": build-pipeline
#import "../diagrams/deployment.typ": deployment

= Infrastruktur, Build & Deployment <kap-infra>

#let ops = containers.filter(c => c.compose == "compose.yaml")
#let kw(name) = k8s.workloads.find(x => x.name == name)
#let frontend-port = kw("frontend").port

#intro(
  audience: ("Betrieb", "DevOps", "Entwickler"),
  lead: [Das Spiel läuft auf Kubernetes in #k8s.workloads.len() getrennten Containern. GitHub Actions testet jede Änderung an `main` und veröffentlicht neue Images; Keel spielt sie innerhalb einer Minute ohne Ausfallzeit ein. Konfiguration und Geheimnisse kommen aus der Umgebung.],
  topics: ([Systemvoraussetzungen], [Betrieb auf Kubernetes], [Inbetriebnahme], [Automatische Updates], [Rollback und Backup], [Start mit Docker Compose], [Lokale Entwicklung], [Build-Pipeline und Images], [Konfiguration]),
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

Für den Betrieb genügt ein Linux-Server mit k3s, `kubectl` und Helm. Ohne Kubernetes reichen Docker und Docker Compose v2 (@sec-compose). Für die Entwicklung kommen JDK 21 und Node.js dazu; Maven lädt der Wrapper beim ersten Aufruf selbst.

== Betrieb auf Kubernetes

Das Manifest #raw(k8s.file) beschreibt den Betrieb auf einem k3s-Cluster mit einem Knoten (#req("E15-01")). Es startet fertige Images aus der GitHub Container Registry und baut nichts selbst. @fig-deployment zeigt die Verteilung, @tab-k8s die Einstellungen.

#figure(deployment(k8s), kind: image, supplement: [Abb.],
  caption: [Drei Container im Cluster; nur das Frontend ist von außen erreichbar],
) <fig-deployment>

#figure(
  caption: [Komponenten aus #raw(k8s.file), generiert],
  table(
    columns: (20mm, 1.2fr, 1fr, 1.1fr),
    table.header[Komponente][Image][Erreichbarkeit][Prüfungen],
    ..k8s.workloads.map(w => (
      [#text(weight: 600, w.name) \ #text(size: 7.5pt, fill: slate, w.kind)],
      text(font: font-mono, size: 7.6pt, w.image.replace("ghcr.io/", "ghcr.io/\u{200B}")),
      text(size: 8.2pt, (
        ([#if w.service_type == "LoadBalancer" [von außen] else [nur im Cluster], Port #raw(w.port)],)
        + (if w.storage != "" { ([Volume #w.storage.replace("Gi", " GiB")],) } else { () })
      ).join(linebreak())),
      text(size: 8.2pt, w.probes.map(p => raw(p)).join(linebreak())),
    )).flatten(),
  ),
) <tab-k8s>

Von außen ist nur Port #raw(frontend-port) erreichbar. Das Frontend liefert die Oberfläche aus und leitet `/api/` an den Service `backend` weiter. Backend und Datenbank sind nur im Cluster erreichbar. Die Spielstände liegen in einem persistenten Volume (#req("E15-04")); es übersteht Neustarts, Updates und das Löschen des Manifests. Die Spielinhalte aus `Story/content-yaml` stecken im Backend-Image und kommen mit jedem neuen Build. Die Readiness des Backends schließt die Datenbank ein; ein Pod bekommt erst Anfragen, wenn er wirklich bereit ist.

== Inbetriebnahme

Die Schritte gelten für einen Linux-Server mit einem Checkout des Repositorys; die README in `k8s/` beschreibt sie mit allen Befehlen.

+ k3s installieren und Keel mit Helm einrichten.
  #shell[```
  curl -sfL https://get.k3s.io | sh -s - --disable traefik
  helm repo add keel https://charts.keel.sh
  helm upgrade --install keel keel/keel -n keel --create-namespace
  ```]
+ Zugangsdaten als Secrets anlegen: `ghcr` für die Registry (Token mit `read:packages`, solange die Images privat sind) und `textadventure-db` für die Datenbank. Die Werte werden eingetippt und landen nie in einer Datei (#req("E15-03")).
  #shell[```
  kubectl create secret generic textadventure-db \
    --from-literal=username=textadventure --from-literal=password="$DB_PASSWORD"
  ```]
+ Optional den Schlüssel der Schul-KI als Secret `textadventure-ai` anlegen. Er wird verdeckt eingegeben und erscheint weder in der Shell-Historie noch in der Prozessliste; ohne ihn startet das Backend ebenfalls.
  #shell[```
  read -rsp "API key: " AI_KEY; echo
  printf '%s' "$AI_KEY" | kubectl create secret generic textadventure-ai \
    --from-file=api-key=/dev/stdin
  unset AI_KEY
  ```]
+ Manifest anwenden und warten, bis alles bereit ist. Beim ersten Start legt Flyway das Schema an und das Backend importiert die Inhalte.
  #shell[```
  kubectl apply -f k8s/textadventure.yaml
  kubectl rollout status deploy/backend
  ```]
+ Mit dem Smoke-Test prüfen. Er kontrolliert Secrets, Volume, Pods, Keel und die HTTP-Endpunkte und schreibt nichts in die Datenbank.
  #shell[```
  bash k8s/smoke-test.sh
  ```]

Das Spiel ist danach unter `http://<host>:`#raw(frontend-port) erreichbar. Optionale Einstellungen der Spieluhr (`GAME_CLOCK_*`) stehen im Manifest; die Referenz steht in @app-config. Ein später angelegter oder geänderter KI-Schlüssel greift nach `kubectl rollout restart deploy/backend`.

== Automatische Updates

Jeder Push auf `main` veröffentlicht neue Images (@sec-pipeline). Keel prüft alle #kw("backend").keel_poll.replace("m", " min") die Images `backend` und `frontend` in der Registry. Ändert sich eines, startet ein Rolling Update: Der neue Pod startet zuerst, der alte stoppt erst, wenn der neue bereit ist (#raw("maxSurge: " + kw("backend").max_surge), #raw("maxUnavailable: " + kw("backend").max_unavailable)). Ein `preStop` von 10 s sorgt dafür, dass laufende Anfragen den alten Pod noch erreichen. `smoke-test.sh --rollout` prüft das: Während eines Neustarts darf keine Anfrage scheitern.

Die Datenbank nutzt ein fest eingetragenes PostgreSQL-Image und wird nie automatisch aktualisiert. Neue Flyway-Migrationen laufen beim Start des neuen Backends; bestehende Daten bleiben erhalten.

== Rollback und Backup

#table(
  columns: (28mm, 1fr),
  table.header[Aufgabe][Vorgehen],
  [Überblick], [`kubectl get pods,svc,pvc`; `kubectl get pods -w` zeigt ein laufendes Update.],
  [Rollback], [`kubectl rollout undo deploy/backend` kehrt zur vorherigen Version zurück. Eine bereits angewendete Migration wird dabei nicht zurückgenommen.],
  [Neu laden], [`kubectl rollout restart deploy/backend deploy/frontend` holt `latest` sofort.],
  [Backup], [`kubectl exec statefulset/database -- sh -c 'pg_dump -U "$POSTGRES_USER" textadventure' > backup.sql`],
  [Logs], [`kubectl logs deploy/backend`, `deploy/frontend` oder `statefulset/database`; Keel unter `kubectl logs -n keel deploy/keel`.],
)

#warning(title: [Datenverlust])[`kubectl delete pvc data-database-0` löscht das Volume und damit alle Spielstände.]

== Start mit Docker Compose <sec-compose>

Ohne Kubernetes startet `compose.yaml` im Wurzelverzeichnis dieselben drei Container auf einem Docker-Host (#req("NFR-09")). Die Zugangsdaten kommen aus einer Datei `.env`, für die `example.env` als Vorlage dient; sie wird nicht committet.

#shell[```
cp example.env .env        # Passwort ändern, optional AI_API_KEY
docker compose up -d
```]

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

@tab-containers zeigt die Container. Das Backend wartet auf den Healthcheck der Datenbank. Die Daten liegen im benannten Volume `database-data`; `docker compose down -v` würde es löschen.

== Lokale Entwicklung

Für die Entwicklung laufen Backend und Frontend direkt aus dem Quellcode. Das Backend braucht eine erreichbare PostgreSQL-Datenbank, etwa als einzelnen Container.

+ PostgreSQL starten.
  #shell[```
  docker run -d --name textadventure-db -p 5432:5432 -e POSTGRES_DB=textadventure \
    -e POSTGRES_USER=textadventure -e POSTGRES_PASSWORD=<passwort> postgres:17-alpine
  ```]
+ Das Backend mit Verbindung und Inhaltsordner starten. Es läuft danach auf Port 8080.
  #shell[```
  cd Backend
  export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/textadventure
  export SPRING_DATASOURCE_USERNAME=textadventure SPRING_DATASOURCE_PASSWORD=<passwort>
  APP_WORLD_CONTENT_PATH="$(cd ../Story/content-yaml && pwd)" ./mvnw spring-boot:run
  ```]
+ In einem zweiten Terminal das Frontend starten. Vite läuft auf Port 5173 und leitet `/api` an das Backend weiter.
  #shell[```
  cd Frontend && npm ci && npm run dev
  ```]

Unter `http://localhost:5173/?mock=1` läuft die Oberfläche auch ohne Backend, mit einer eigenen Demo-Welt.

== Build-Pipeline und Images <sec-pipeline>

Zwei Workflows greifen ineinander (@fig-pipeline). Der Anwendungs-Workflow testet bei jedem Pull Request und Push auf `main`; nur ein Push veröffentlicht Images und legt ein Release an. Danach baut der Doku-Workflow dieses Dokument, prüft es und hängt es als `answer-key-dokumentation.pdf` an dasselbe Release.

#figure(build-pipeline(ci-jobs), kind: image, supplement: [Abb.],
  caption: [Tests und Versionsbestimmung laufen parallel; nach Images und Release folgt das PDF],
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
  [Dokumentation], [PDF mit derselben Version am Release; ein Fehler darin hält die Images nicht auf.],
)

#listing(".github/workflows/release.yml", from: "Image-Namen und nächste Version", to: "RANGE=\"${LAST}..HEAD\"", after: 1, caption: [Die nächste Version ergibt sich aus dem letzten Tag]) <lst-version>

@lst-version zeigt, wie der Workflow die nächste Version bestimmt.

== Konfiguration

Alle Parameter kommen aus `application.properties`, dem Kubernetes-Manifest, `compose.yaml` oder Umgebungsvariablen (#req("E15-03")). @tab-config-short zeigt die wichtigsten, @app-config alle.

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

#warning(title: [Geheimnisse])[Passwörter und API-Schlüssel gehören nie ins Repository. Auf Kubernetes liegen sie in Secrets; die Dateien `.env` und `Backend/.env` sind von Git ausgeschlossen.]

Das Backend meldet seinen Zustand über `/actuator/health` mit Liveness und Readiness; die Readiness schließt die Datenbank ein. Beim Herunterfahren beendet es laufende Anfragen innerhalb von 20 s (`server.shutdown=graceful`).

#summary(
  [#k8s.workloads.len() getrennte Container auf Kubernetes; nur das Frontend ist von außen erreichbar.],
  [Jede Änderung an `main` wird getestet und veröffentlicht; Keel spielt sie ohne Ausfallzeit ein.],
  [Spielstände liegen in einem persistenten Volume; Backup mit `pg_dump`, Rollback mit `rollout undo`.],
  [Ohne Kubernetes startet `docker compose up -d` dieselben Container.],
)
