#import "../template/brand.typ": *
#import "../template/components.typ": *
#import "../template/data.typ": *

= Systemarchitektur <kap-arch>

#intro(
  audience: ("Entwickler", "Betrieb"),
  lead: [Das System ist ein modularer Monolith mit drei Laufzeitbausteinen: Frontend, Backend und Datenbank. Die Game Logic im Backend ist die einzige Instanz, die den Spielstand ändert.],
  topics: ([Systemkontext], [Komponenten und Zuständigkeiten], [Abhängigkeitsregeln], [Architekturmuster], [Repository-Struktur]),
)

== Systemkontext

@fig-context zeigt das System von außen. Spielende nutzen es über den Browser. Das Story-Team pflegt Inhalte als YAML-Dateien im Repository. Die Schul-KI ist das einzige externe System; sie deutet Eingaben, die der Parser nicht erkennt.

#diagram("context", width: 100%,
  caption: [Die KI ist ein externer Dienst, der nur Vorschläge liefert],
  alt: "Kontextdiagramm mit Spieler, Story-Team, Content-Dateien, dem System Answer Key und der Schul-KI.") <fig-context>

#decision(adr: [ADR-0002 (@adr-0002)], title: [KI deutet, Game Logic entscheidet])[Die KI ändert nie direkt den Spielstand. Sie liefert eine strukturierte Aktion, die das Backend prüft.]

== Komponenten und Zuständigkeiten

Das Backend gliedert sich in fachliche Pakete unter `at.htl.textadventure`. @fig-components zeigt die Pakete und ihre Abhängigkeiten. Die Pfeile zeigen in Richtung der Abhängigkeit; @tab-components beschreibt jede Komponente in einem Satz.

#diagram("components", width: 88%,
  caption: [Alle Abhängigkeiten zeigen zur Domäne; sie kennt weder HTTP noch KI noch Datenbank],
  alt: "Komponentendiagramm: Frontend ruft api auf. api nutzt application. application nutzt command, time und persistence. command und time nutzen domain. command nutzt ai nur bei unbekannten Eingaben. persistence greift auf PostgreSQL zu, ai auf die Schul-KI.") <fig-components>

#figure(
  caption: [Jede Komponente hat genau eine Zuständigkeit],
  table(
    columns: (30mm, 1fr),
    table.header[Komponente][Zuständigkeit],
    [Frontend], [Nimmt Eingaben an und zeigt den Textverlauf; es enthält keine Spiellogik (#req("E13-09")).],
    [`api`], [Übersetzt HTTP in Anwendungsaufrufe und kapselt DTOs und Sitzung.],
    [`application`], [Orchestriert einen Befehl, öffnet Transaktionen und prüft Berechtigungen.],
    [`command`], [Parst Text deterministisch in typisierte Aktionen und führt sie über Handler aus.],
    [`ai`], [Kapselt die Schul-KI hinter einem Adapter und prüft deren Antworten gegen das Schema.],
    [`domain`], [Enthält Kacheln, Räume, Spieler, Objekte, Regeln und Events.],
    [`worlddefinition`], [Lädt und validiert die YAML-Inhalte und synchronisiert sie in die Datenbank.],
    [`time`], [Führt die autoritative Spieluhr und künftige Zeitpläne.],
    [`persistence`], [Bildet Entities und Repositories auf PostgreSQL ab.],
    [`config`], [Verdrahtet die Spring-Infrastruktur.],
  ),
) <tab-components>

== Abhängigkeitsregeln

Drei Regeln halten die Architektur stabil:

+ Die Domäne hängt nicht von React, HTTP-Controllern, KI-SDKs oder globalem, veränderlichem Zustand ab.
+ Nur das Backend greift auf die Datenbank zu. Weder KI noch Frontend lesen oder schreiben dort (#req("E12-04")).
+ Clients senden Anfragen, nie Zustand. Der Server übernimmt Client-Daten nie direkt als Spielstand (#req("NFR-05")).

== Architekturmuster

#table(
  columns: (36mm, 1fr),
  table.header[Muster][Einsatz im Projekt],
  [Modularer Monolith], [Ein Spring-Boot-Dienst mit klaren Paketgrenzen statt Microservices; keine zusätzlichen Queues oder Broker ohne konkrete Anforderung.],
  [Command], [Jede Eingabe wird zu genau einer typisierten Aktion wie `MOVE` oder `TALK`. Handler führen sie aus.],
  [Adapter], [Der KI-Zugang liegt hinter einer austauschbaren Schnittstelle (#req("E14-03")).],
  [Autoritativer Server], [Die Game Logic entscheidet jeden Konflikt, etwa wer ein einmaliges Item erhält (#req("E10-04")).],
  [Daten statt Code], [Räume, Items, NPCs, Quests und Events sind Inhalte, keine Klassen (#req("NFR-08")).],
  [Zustandsautomat], [Eingaben, Quests und Events durchlaufen definierte Zustände (@kap-engine).],
)

#decision(adr: [ADR-0001 (@adr-0001)], title: [Modularer Monolith])[Das Backend ist ein einzelner Spring-Boot-Dienst mit fachlichen Paketen.]

== Repository-Struktur

Code, Inhalte und Dokumentation liegen in einem Repository. Jeder Bereich hat einen eigenen Ordner und eine eigene README.

#shell(caption: [Kommentierte Ordnerstruktur des Repositorys])[
```
.
├── AGENTS.md                   Regeln für Umsetzung, Tests und Doku
├── functional-requirements.md  Anforderungsliste mit IDs
├── Backend/                    Spring Boot, Maven-Wrapper, Dockerfile
│   └── src/main/java/at/htl/textadventure/
│       ├── api/  application/  command/  ai/
│       ├── domain/  worlddefinition/  time/
│       └── persistence/  config/
├── Frontend/                   React, Vite, nginx-Konfiguration
├── Story/
│   ├── Main_Plot/              Handlung und Mechaniken
│   ├── Characters/             Figurenprofile (8 Ordner)
│   └── content-yaml/           Spielinhalte als YAML
├── Docker/Dockerfile           Kombiniertes Release-Image
├── docs/                       Diese Dokumentation (Typst, D2)
└── .github/workflows/          CI für Anwendung und Doku
```
]

#summary(
  [Drei Laufzeitbausteine: Frontend, Backend, PostgreSQL; die Schul-KI ist extern.],
  [Fachliche Pakete im Backend; alle Abhängigkeiten zeigen zur Domäne.],
  [Nur die Game Logic ändert den Spielstand; nur das Backend spricht mit der Datenbank.],
  [Muster: modularer Monolith, Command, Adapter, autoritativer Server, Daten statt Code.],
)
