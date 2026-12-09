#!/usr/bin/env python3
"""Generate documentation data directly from code and content.

Outputs (all into docs/generated/, which is not versioned):
  stats.json         key figures (content, requirements, actions, story)
  commands.json      command reference derived from Story/content-yaml/actions.yaml
  config.json        configuration parameters (Spring, Compose, Dockerfiles, world.yaml)
  versions.json      tool and image versions (pom.xml, package.json, workflow, Dockerfiles)
  requirements.json  all requirement rows from functional-requirements.md
  containers.json    services of compose.yaml
  k8s.json           workloads of k8s/textadventure.yaml
  packages.json      backend packages with class counts and import dependencies
  endpoints.json     REST endpoints from the controllers in api/ (auth, bodies, status codes)
  interfaces.json    Java interfaces with methods and implementations
  uml-interfaces.d2  UML class diagram of these interfaces
  parser.json        phrases the deterministic command parser accepts
  db-schema.json/.d2 database tables from the Flyway migrations
  tests.json         test counts of backend and frontend
  ci.json            jobs of the release workflow, the docs workflow and the latest version tag
  status.json        implementation status from docs/status.yaml (evidence checked)
  world-tiles.d2     tile map of every room in rooms.yaml
  entity-world.d2    entity model of rooms, tiles, items and objects
  entity-story.d2    entity model of NPCs, dialogs, quests, events and recipes

Usage: python docs/tools/generate.py   (run from anywhere)
"""
from __future__ import annotations

import json
import os
import subprocess
import re
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[2]
CONTENT = ROOT / "Story" / "content-yaml"
OUT = ROOT / "docs" / "generated"


def load(name: str) -> dict:
    with open(CONTENT / f"{name}.yaml", encoding="utf-8") as fh:
        return yaml.safe_load(fh)


def rel(p: Path) -> str:
    return str(p.relative_to(ROOT))


# ------------------------------------------------------------------ requirements
def parse_requirements() -> list[dict]:
    rows, section = [], None
    for line in (ROOT / "functional-requirements.md").read_text(encoding="utf-8").splitlines():
        m = re.match(r"^## (.+)$", line)
        if m:
            section = m.group(1).strip()
            continue
        m = re.match(r"^\| `([A-Z0-9-]+)` \| (.+?) \| \*\*(\w+'?\w*)\*\* \| (.+?) \| (.+?) \|$", line)
        if m:
            rows.append({
                "id": m.group(1),
                "text": m.group(2).replace("&lt;", "<").replace("&gt;", ">"),
                "priority": m.group(3),
                "teams": [t.strip() for t in m.group(4).split(",")],
                "section": section,
            })
    return rows


# ------------------------------------------------------------------ stats
def stats(reqs: list[dict]) -> dict:
    rooms = load("rooms")["rooms"]
    actions = load("actions")["outputSchema"]["oneOf"]
    action_types = sorted({a["properties"]["type"]["const"] for a in actions})
    prio = {}
    for r in reqs:
        prio[r["priority"]] = prio.get(r["priority"], 0) + 1
    epics = sorted({r["id"].split("-")[0] for r in reqs if r["id"].startswith("E")})
    characters = sorted(p.name for p in (ROOT / "Story" / "Characters").iterdir() if p.is_dir())
    return {
        "content": {
            "rooms": len(rooms),
            "tiles": sum(len(r.get("tiles", [])) for r in rooms),
            "connections": sum(len(r.get("connections", [])) for r in rooms),
            "items": len(load("items")["items"]),
            "objects": len(load("objects")["objects"]),
            "npcs": len(load("npcs")["npcs"]),
            "dialogs": len(load("dialogs")["dialogs"]),
            "events": len(load("events")["events"]),
            "quests": len(load("quests")["quests"]),
            "recipes": len(load("recipes")["recipes"]),
            "schedules": len(load("schedules")["schedules"]),
            "files": len(list(CONTENT.glob("*.yaml"))),
        },
        "actions": {"types": action_types, "count": len(action_types), "variants": len(actions)},
        "requirements": {
            "total": len(reqs),
            "epics": len(epics),
            "nfr": sum(1 for r in reqs if r["id"].startswith("NFR")),
            "by_priority": prio,
        },
        "story": {"characters": characters, "character_count": len(characters)},
    }


# ------------------------------------------------------------------ commands
# Example phrases are taken from functional-requirements.md and Project_Overview.md.
EXAMPLES = {
    "LOOK": ("look", "E04-01"),
    "LOOK_AT": ("look at blackboard", "E04-02"),
    "MOVE": ("„I walk to the right“ → MOVE EAST", "E01-03"),
    "PICK_UP": ("take chalk", "E04-05"),
    "DROP": ("drop chalk", "E04-05"),
    "USE_ITEM": ("use key on door", "E05-06"),
    "COMBINE_ITEMS": ("combine flashlight with battery", "E05-06"),
    "TALK": ("talk to teacher", "E06-02"),
    "START_QUEST": ("start quest find-chalk", "E09-03"),
    "INVENTORY": ("inventory", "E05-09"),
    "HELP": ("help", "E13-11"),
    "TIME": ("time", "E08-06"),
    "QUESTS": ("show quests", "E09-06"),
    "UNKNOWN": ("„I fly to the moon“", "E01-05"),
}
EFFECT = {
    "LOOK": "Zeigt Raum, Richtungen, sichtbare Objekte und NPCs.",
    "LOOK_AT": "Beschreibt ein sichtbares Objekt oder einen NPC im Detail.",
    "MOVE": "Bewegt die Figur um genau eine Kachel.",
    "PICK_UP": "Nimmt ein sichtbares Item in das Inventar auf.",
    "DROP": "Legt ein Item aus dem Inventar ab.",
    "USE_ITEM": "Benutzt ein Item, optional an einem sichtbaren Ziel.",
    "COMBINE_ITEMS": "Kombiniert zwei Items oder ein Item mit einem Objekt.",
    "TALK": "Startet ein Gespräch mit einem sichtbaren NPC.",
    "START_QUEST": "Nimmt eine verfügbare Quest an.",
    "INVENTORY": "Zeigt Inhalt und Gewicht des Inventars.",
    "HELP": "Zeigt die Spielhilfe.",
    "TIME": "Zeigt Datum und Uhrzeit der Spielwelt.",
    "QUESTS": "Listet die aktiven Quests mit ihren offenen Zielen.",
    "UNKNOWN": "Ändert nichts; liefert Erklärung oder Rückfrage.",
}


def commands() -> list[dict]:
    out = []
    for variant in load("actions")["outputSchema"]["oneOf"]:
        props = variant["properties"]
        t = props["type"]["const"]
        fields = []
        for k, v in props.items():
            if k == "type":
                continue
            extra = ""
            if "enum" in v:
                extra = " (" + ", ".join(v["enum"]) + ")"
            elif v.get("type") == "array":
                extra = f" ({v.get('minItems')}–{v.get('maxItems')} Keys)"
            fields.append({
                "name": k,
                "required": k in variant.get("required", []),
                "hint": extra.strip(" ()"),
                "description": v.get("description", ""),
            })
        ex, src = EXAMPLES.get(t, ("", ""))
        if t == "COMBINE_ITEMS" and "targetObjectKey" in props:
            ex, src = ("combine chalk with blackboard", "E05-06")
        out.append({"type": t, "fields": fields, "example": ex, "source": src, "effect": EFFECT.get(t, "")})
    return out


# ------------------------------------------------------------------ configuration
def parse_properties(path: Path) -> list[dict]:
    rows, comment = [], []
    for line in path.read_text(encoding="utf-8").splitlines():
        s = line.strip()
        if s.startswith("#"):
            comment.append(s.lstrip("# ").strip())
            continue
        if not s:
            comment = []
            continue
        k, _, v = s.partition("=")
        rows.append({"key": k.strip(), "default": v.strip(), "source": rel(path), "comment": " ".join(comment)})
    return rows


CONFIG_PURPOSE = {
    "spring.application.name": ("String", "Anwendungsname in Logs und Actuator"),
    "server.port": ("Integer", "HTTP-Port des Backends"),
    "logging.level.root": ("Enum", "Grundstufe aller Logs"),
    "logging.level.at.htl.textadventure": ("Enum", "Logstufe des eigenen Codes; DEBUG zeigt Sperren, Commits und Echtzeit-Details"),
    "logging.level.org.springframework.web": ("Enum", "Bleibt auf INFO, damit keine Anfrageinhalte im Log landen"),
    "logging.level.org.springframework.jdbc": ("Enum", "Bleibt auf INFO, damit keine SQL-Parameter im Log landen"),
    "logging.pattern.console": ("Text", "Zeilenformat mit Zeitstempel, Stufe, Thread sowie Anfrage-, Befehls- und Spieler-ID"),
    "server.shutdown": ("Enum", "Laufende Anfragen beim Herunterfahren fertig bearbeiten"),
    "spring.lifecycle.timeout-per-shutdown-phase": ("Dauer", "Höchstdauer des geordneten Herunterfahrens"),
    "spring.sql.init.mode": ("Enum", "Keine SQL-Initialisierung außerhalb von Flyway"),
    "spring.flyway.locations": ("Pfad", "Ort der versionierten Datenbank-Migrationen"),
    "spring.flyway.clean-disabled": ("Boolean", "Verhindert das Löschen der Datenbank durch Flyway"),
    "spring.flyway.baseline-on-migrate": ("Boolean", "Keine automatische Baseline bestehender Datenbanken"),
    "spring.flyway.validate-on-migrate": ("Boolean", "Prüft beim Start, ob Migrationen unverändert sind"),
    "app.sessions.ttl": ("Dauer", "Gültigkeit einer Sitzung"),
    "game.clock.real-day-duration": ("Dauer", "Echtzeit für einen Spieltag"),
    "game.clock.start-date-time": ("ISO-Datum", "Startzeitpunkt der Spielzeit"),
    "game.clock.scale-version": ("Zahl", "Version der Zeitskala; höher nötig, um die Skala zu ändern"),
    "game.clock.initialize-on-startup": ("Boolean", "Spieluhr beim Start anlegen, falls sie fehlt"),
    "management.endpoints.web.exposure.include": ("Liste", "Nach außen freigegebene Actuator-Endpunkte"),
    "management.endpoint.health.probes.enabled": ("Boolean", "Liveness- und Readiness-Probes aktivieren"),
    "management.endpoint.health.group.readiness.include": ("Liste", "Bestandteile der Readiness-Prüfung"),
    "ai.base-url": ("URL", "Adresse der Schul-KI"),
    "ai.model": ("String", "Sprachmodell der Schul-KI"),
    "ai.api-key": ("Secret", "Schlüssel für die Schul-KI; leer = Spiel ohne KI"),
    "SPRING_DATASOURCE_URL": ("JDBC-URL", "Verbindung zur PostgreSQL-Datenbank"),
    "SPRING_DATASOURCE_USERNAME": ("String", "Datenbank-Benutzer"),
    "SPRING_DATASOURCE_PASSWORD": ("Secret", "Datenbank-Passwort"),
    "SPRING_PROFILES_ACTIVE": ("String", "Aktives Spring-Profil"),
    "APP_WORLD_CONTENT_PATH": ("Pfad", "Ordner mit den YAML-Inhalten für den Import"),
    "POSTGRES_DB": ("String", "Name der Datenbank"),
    "POSTGRES_USER": ("String", "Datenbank-Benutzer des Containers"),
    "POSTGRES_PASSWORD": ("Secret", "Datenbank-Passwort des Containers"),
    "POSTGRES_PORT": ("Integer", "Lokaler Port der Entwicklungsdatenbank"),
    "startTileKey": ("Key", "Startkachel neuer Spieler"),
    "gameTime.startDateTime": ("ISO-Datum", "Startzeitpunkt der Spielzeit (Inhaltsangabe)"),
    "gameTime.realSecondsPerGameDay": ("Zahl", "Echtzeit-Sekunden pro Spieltag (Inhaltsangabe)"),
    "gameTime.scaleVersion": ("Zahl", "Version der Zeitskala (Inhaltsangabe)"),
}


# Defaults shown as a label instead of the value (no server addresses, no overlong values)
HIDDEN_DEFAULTS = {"ai.base-url": "Schul-KI", "AI_BASE_URL": "Schul-KI",
                   "ai.model": "Qwen3.5-9B", "AI_MODEL": "Qwen3.5-9B",
                   # too long for a table cell; the full pattern is in application.properties
                   "logging.pattern.console": "siehe application.properties"}


COMPOSE_FILES = (
    ("compose.yaml", "Betrieb"),
)


def prop_env(value: str) -> tuple[str | None, str]:
    """Split a Spring placeholder ${ENV:default} into (ENV, default)."""
    m = re.fullmatch(r"\$\{([A-Z0-9_]+):([^}]*)\}", value)
    return (m.group(1), m.group(2)) if m else (None, value)


def config() -> list[dict]:
    rows = []
    props = ROOT / "Backend/src/main/resources/application.properties"
    for r in parse_properties(props):
        env, default = prop_env(r["default"])
        t, p = CONFIG_PURPOSE.get(r["key"], ("", r["comment"]))
        default = HIDDEN_DEFAULTS.get(r["key"], default)
        if t == "Secret":
            default = "(Secret)"
        rows.append({"group": "Backend", "key": r["key"], "default": default, "env": env or "",
                     "type": t, "purpose": p, "source": r["source"]})

    seen = {r["key"] for r in rows} | {r["env"] for r in rows if r["env"]}
    for compose, label in COMPOSE_FILES:
        path = ROOT / compose
        if not path.exists():
            continue
        doc = yaml.safe_load(path.read_text(encoding="utf-8"))
        for svc_name, svc in doc.get("services", {}).items():
            for k, v in (svc.get("environment") or {}).items():
                if k in seen:
                    continue
                seen.add(k)
                t, p = CONFIG_PURPOSE.get(k, ("", ""))
                default = str(v)
                m = re.fullmatch(r"\$\{([A-Z0-9_]+):?([-?])([^}]*)\}", default)
                if m:
                    default = "(Pflicht)" if m.group(2) == "?" else m.group(3)
                if t == "Secret":
                    default = "(Secret)"
                rows.append({"group": "Container", "key": k, "default": default, "env": "",
                             "type": t, "purpose": p, "source": f"{compose} · {svc_name}"})

    env_example = ROOT / "Backend/.env.example"
    if env_example.exists():
        for line in env_example.read_text(encoding="utf-8").splitlines():
            m = re.match(r"^([A-Z0-9_]+)=", line)
            if m and m.group(1) not in seen:
                seen.add(m.group(1))
                t, p = CONFIG_PURPOSE.get(m.group(1), ("", ""))
                rows.append({"group": "Container", "key": m.group(1), "default": "(siehe Datei)", "env": "",
                             "type": t, "purpose": p, "source": "Backend/.env.example"})

    world = load("world")
    t, p = CONFIG_PURPOSE["startTileKey"]
    rows.append({"group": "Spielwelt", "key": "startTileKey", "default": world["startTileKey"], "env": "",
                 "type": t, "purpose": p, "source": "Story/content-yaml/world.yaml"})
    for k, v in world["gameTime"].items():
        t, p = CONFIG_PURPOSE.get("gameTime." + k, ("", ""))
        rows.append({"group": "Spielwelt", "key": "gameTime." + k, "default": str(v), "env": "",
                     "type": t, "purpose": p, "source": "Story/content-yaml/world.yaml"})
    return rows


# ------------------------------------------------------------------ kubernetes
K8S_FILE = "k8s/textadventure.yaml"


def k8s() -> dict:
    """Workloads of the Kubernetes manifest: kind, image, service, storage, probes, updates."""
    path = ROOT / K8S_FILE
    if not path.exists():
        return {"file": K8S_FILE, "workloads": []}
    docs = [d for d in yaml.safe_load_all(path.read_text(encoding="utf-8")) if d]
    services = {d["metadata"]["name"]: d for d in docs if d.get("kind") == "Service"}
    workloads = []
    for d in docs:
        if d.get("kind") not in ("Deployment", "StatefulSet"):
            continue
        name = d["metadata"]["name"]
        spec = d["spec"]
        pod = spec["template"]["spec"]
        c = pod["containers"][0]
        svc = services.get(name, {}).get("spec", {})
        probes = []
        for key, label in (("startupProbe", "Start"), ("readinessProbe", "Readiness"), ("livenessProbe", "Liveness")):
            pr = c.get(key)
            if not pr:
                continue
            if "httpGet" in pr:
                probes.append(f"{label} {pr['httpGet']['path']}")
            else:
                probes.append(f"{label} pg_isready")
        refs = [e["valueFrom"]["secretKeyRef"] for e in c.get("env", [])
                if isinstance(e.get("valueFrom"), dict) and "secretKeyRef" in e["valueFrom"]]
        secrets = sorted({r["name"] + (" (optional)" if r.get("optional") else "") for r in refs})
        secrets += [s["name"] for s in pod.get("imagePullSecrets", [])]
        storage = ""
        for t in spec.get("volumeClaimTemplates", []):
            storage = t["spec"]["resources"]["requests"]["storage"]
        ann = d["metadata"].get("annotations", {})
        ru = spec.get("strategy", {}).get("rollingUpdate", {})
        workloads.append({
            "name": name,
            "kind": d["kind"],
            "image": c["image"],
            "service_type": svc.get("type", "ClusterIP"),
            "port": str(svc["ports"][0]["port"]) if svc.get("ports") else "",
            "storage": storage,
            "probes": probes,
            "secrets": secrets,
            "keel_poll": ann.get("keel.sh/pollSchedule", "").replace("@every ", ""),
            "max_surge": str(ru.get("maxSurge", "")),
            "max_unavailable": str(ru.get("maxUnavailable", "")),
            "pre_stop": " ".join(c.get("lifecycle", {}).get("preStop", {}).get("exec", {}).get("command", [])),
        })
    return {"file": K8S_FILE, "workloads": workloads}


# ------------------------------------------------------------------ containers
def containers() -> list[dict]:
    out = []
    for compose, label in COMPOSE_FILES:
        path = ROOT / compose
        if not path.exists():
            continue
        doc = yaml.safe_load(path.read_text(encoding="utf-8"))
        for name, svc in doc.get("services", {}).items():
            vols = []
            for v in svc.get("volumes") or []:
                if isinstance(v, str):
                    vols.append(v)
                else:
                    ro = " (nur lesen)" if v.get("read_only") else ""
                    vols.append(f"{v.get('source')} → {v.get('target')}{ro}")
            deps = svc.get("depends_on") or []
            if isinstance(deps, dict):
                deps = [f"{k} ({(c or {}).get('condition', '').replace('service_', '')})".replace(" ()", "")
                        for k, c in deps.items()]
            hc = svc.get("healthcheck")
            out.append({
                "compose": compose, "purpose": label, "service": name,
                "image": svc.get("image") or ("Build: " + str(svc.get("build"))),
                "ports": [str(p) for p in svc.get("ports") or []],
                "volumes": vols,
                "depends_on": deps,
                "healthcheck": " ".join(hc["test"][1:]).replace("$$", "$") if hc and isinstance(hc.get("test"), list) else "",
                "restart": svc.get("restart", ""),
                "env": list((svc.get("environment") or {}).keys()),
            })
    return out


# ------------------------------------------------------------------ diagrams
DIR = {"NORTH": (0, -1), "SOUTH": (0, 1), "EAST": (1, 0), "WEST": (-1, 0)}


def world_tiles_d2() -> str:
    rooms = load("rooms")["rooms"]
    world = load("world")
    items = load("items")["items"]
    objects = load("objects")["objects"]
    npcs = load("npcs")["npcs"]
    lines = ["# generated by docs/tools/generate.py from Story/content-yaml/rooms.yaml", "...@_theme", "direction: right", ""]
    for room in rooms:
        rid = room["key"]
        lines.append(f'{q(rid)}: "{room["name"]}  ·  {rid}" {{')
        lines.append("  class: room")
        tiles = {(t["x"], t["y"]): t for t in room["tiles"]}
        xs = range(min(x for x, _ in tiles), max(x for x, _ in tiles) + 1)
        ys = range(min(y for _, y in tiles), max(y for _, y in tiles) + 1)
        # a grid keeps the geography: x grows to the right, y downwards
        lines.append(f"  grid-columns: {len(xs)}")
        lines.append("  grid-gap: 90")
        for y in ys:
            for x in xs:
                t = tiles.get((x, y))
                if t is None:
                    lines.append(f'  "empty-{x}-{y}": "" {{ style.opacity: 0 }}')
                    continue
                here = []
                here += [f'■ {o["name"]}' for o in objects if o.get("tileKey") == t["key"]]
                here += [f'◆ {i["name"]}' for i in items if i.get("initialTileKey") == t["key"]]
                here += [f'● {n["name"]}' for n in npcs if n.get("initialTileKey") == t["key"]]
                label = f'{t["key"]}\\n({t["x"]}, {t["y"]}, {t["z"]})'
                if here:
                    label += "\\n" + "\\n".join(here)
                cls = "tile-start" if t["key"] == world["startTileKey"] else "tile"
                lines.append(f'  {q(t["key"])}: "{label}" {{ class: {cls} }}')
        # a passage usable both ways becomes one edge with two arrowheads
        conns = room.get("connections", [])
        pairs = {(c["fromTileKey"], c["toTileKey"]): c for c in conns}
        done = set()
        for c in conns:
            a, b = c["fromTileKey"], c["toTileKey"]
            if (a, b) in done:
                continue
            door = c.get("doorKey") or pairs.get((b, a), {}).get("doorKey")
            style = "door" if door else "passage"
            if (b, a) in pairs:
                done |= {(a, b), (b, a)}
                lbl = f'Tür {door}' if door else ""
                lines.append(f'  {q(a)} <-> {q(b)}: "{lbl}" {{ class: {style} }}')
            else:
                done.add((a, b))
                lbl = c["direction"] + (f' · Tür {door}' if door else "")
                lines.append(f'  {q(a)} -> {q(b)}: "{lbl}" {{ class: {style} }}')
        lines.append("}")
    return "\n".join(lines) + "\n"


def q(s: str) -> str:
    return '"' + s + '"'


ENTITY_SPEC = [
    ("World", "world", None),
    ("Room", "rooms", "rooms"),
    ("Tile", "rooms", ("rooms", "tiles")),
    ("Connection", "rooms", ("rooms", "connections")),
    ("Item", "items", "items"),
    ("Object", "objects", "objects"),
    ("NPC", "npcs", "npcs"),
    ("Dialog", "dialogs", "dialogs"),
    ("DialogNode", "dialogs", ("dialogs", "nodes")),
    ("Schedule", "schedules", "schedules"),
    ("Event", "events", "events"),
    ("Quest", "quests", "quests"),
    ("Objective", "quests", ("quests", "objectives")),
    ("Recipe", "recipes", "recipes"),
]
ENTITY_SKIP = {"tiles", "connections", "nodes", "objectives", "notes", "entries", "choices", "actions", "rewards", "schemaVersion"}
TYPE_NAMES = {"str": "string", "int": "int", "float": "number", "bool": "bool", "list": "list", "dict": "map"}


def entity_table(name: str, file: str, path) -> list[str]:
    data = load(file)
    if path is None:
        sample = data
    elif isinstance(path, str):
        sample = data[path][0]
    else:
        sample = data[path[0]][0][path[1]][0]
    lines = [f"{name}: {{", "  shape: sql_table"]
    for k, v in sample.items():
        if k in ENTITY_SKIP:
            continue
        if k in ("key", "worldKey"):
            lines.append(f'  "{k}": string {{constraint: primary_key}}')
            continue
        if k.endswith("Key") or k.endswith("Keys"):
            typ = "→ ref"
        else:
            typ = TYPE_NAMES.get(type(v).__name__, "ref") if v is not None else "ref"
        lines.append(f'  "{k}": {typ}')
    lines.append("}")
    return lines


def entity_model_d2(names: list[str], rels: list[tuple[str, str, str]], ghosts: list[str] = (), direction: str = "right") -> str:
    lines = ["# generated by docs/tools/generate.py from Story/content-yaml/*.yaml", "...@_theme", f"direction: {direction}", ""]
    for name, file, path in ENTITY_SPEC:
        if name in names:
            lines += entity_table(name, file, path)
    for g in ghosts:
        lines.append(f'{g}: "{g}" {{class: external}}')
    lines.append("")
    for a, b, l in rels:
        lines.append(f'{a} -> {b}: "{l}"')
    return "\n".join(lines) + "\n"


# ------------------------------------------------------------------ versions
def versions() -> list[dict]:
    rows = []
    pom = (ROOT / "Backend/pom.xml").read_text(encoding="utf-8")
    boot = re.search(r"<artifactId>spring-boot-starter-parent</artifactId>\s*<version>([^<]+)</version>", pom).group(1)
    java = re.search(r"<java.version>([^<]+)</java.version>", pom).group(1)
    rows.append({"tool": "Java (JDK)", "version": java, "source": "Backend/pom.xml"})
    rows.append({"tool": "Spring Boot", "version": boot, "source": "Backend/pom.xml"})
    tc = re.search(r"<testcontainers.version>([^<]+)</testcontainers.version>", pom)
    if tc:
        rows.append({"tool": "Testcontainers", "version": tc.group(1), "source": "Backend/pom.xml"})
    wrapper = (ROOT / "Backend/.mvn/wrapper/maven-wrapper.properties").read_text(encoding="utf-8")
    mvn = re.search(r"apache-maven-([\d.]+)-bin", wrapper).group(1)
    rows.append({"tool": "Maven (über Wrapper)", "version": mvn, "source": "Backend/.mvn/wrapper/maven-wrapper.properties"})
    pkg = json.loads((ROOT / "Frontend/package.json").read_text(encoding="utf-8"))
    deps = {**pkg.get("dependencies", {}), **pkg.get("devDependencies", {})}
    for name, label in (("react", "React"), ("typescript", "TypeScript"), ("vite", "Vite"), ("vitest", "Vitest"), ("oxlint", "oxlint")):
        if name in deps:
            rows.append({"tool": label, "version": deps[name], "source": "Frontend/package.json"})
    wf = (ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8")
    node = re.search(r'node-version:\s*"?(\d+)', wf).group(1)
    rows.append({"tool": "Node.js", "version": node, "source": ".github/workflows/release.yml"})
    docs_pkg = json.loads((ROOT / "docs/package.json").read_text(encoding="utf-8"))
    docs_deps = {**docs_pkg.get("dependencies", {}), **docs_pkg.get("devDependencies", {})}
    for name, label in (("astro", "Astro"), ("@astrojs/starlight", "Starlight")):
        if name in docs_deps:
            rows.append({"tool": label, "version": docs_deps[name], "source": "docs/package.json"})
    d2 = re.search(r"ARG D2_VERSION=([\d.]+)", (ROOT / "Docker/docs.Dockerfile").read_text(encoding="utf-8"))
    if d2:
        rows.append({"tool": "D2", "version": d2.group(1), "source": "Docker/docs.Dockerfile"})
    files = sorted(str(p.relative_to(ROOT)) for p in (ROOT / "Docker").glob("*.Dockerfile"))
    files += [f for f, _ in COMPOSE_FILES if (ROOT / f).exists()]
    if (ROOT / "Backend/Dockerfile").exists():
        files.append("Backend/Dockerfile")
    seen = set()
    for f in files:
        for img in re.findall(r"(?:FROM|image:)\s+([\w./-]+:[\w.-]+)", (ROOT / f).read_text(encoding="utf-8")):
            if img.startswith("ghcr.io/") or img in seen:
                continue
            seen.add(img)
            rows.append({"tool": "Image " + img.split(":")[0], "version": img.split(":")[1], "source": f})
    return rows


# ------------------------------------------------------------------ backend code
JAVA = ROOT / "Backend/src/main/java/at/htl/textadventure"

PACKAGE_PURPOSE = {
    "api": "HTTP-Endpunkte, DTOs, Sitzung und Fehlerantworten",
    "application": "Ablauf eines Befehls, Transaktionen, Sitzungen, Import-Synchronisation",
    "command": "Deterministischer Parser und typisierte Befehle",
    "config": "Spring-Konfiguration und Einstellungen",
    "domain": "Kacheln, Verbindungen, Bewegungs- und Ansichtsregeln",
    "engine": "Reine Spiellogik: Zustand rein, Ergebnis raus",
    "persistence": "JDBC-Zugriff auf PostgreSQL",
    "realtime": "Server-Sent Events nach erfolgreichem Commit",
    "time": "Autoritative Spieluhr",
    "worlddefinition": "YAML-Modelle, Laden und Prüfen der Inhalte",
    "ai": "Schul-KI hinter austauschbarem Adapter; Parser zuerst, jede Antwort gegen den Vertrag geprüft",
}


def packages() -> list[dict]:
    rows = []
    for d in sorted(p for p in JAVA.iterdir() if p.is_dir()):
        n = len(list(d.rglob("*.java")))
        rows.append({"name": d.name, "classes": n, "purpose": PACKAGE_PURPOSE.get(d.name, "")})
    return rows


def package_deps() -> dict[str, list[str]]:
    """Package-level dependencies from the import statements (config is wiring only)."""
    deps = {}
    for d in sorted(p for p in JAVA.iterdir() if p.is_dir()):
        found = set()
        for f in d.rglob("*.java"):
            found |= set(re.findall(r"^import at\.htl\.textadventure\.([a-z]+)", f.read_text(encoding="utf-8"), re.M))
        deps[d.name] = sorted(found - {d.name})
    return deps


ENDPOINT_PURPOSE = {
    "GET /api/hello": "Verbindungstest",
    "GET /api/help": "Hilfetext für Spielende",
    "POST /api/sessions": "Neue Sitzung mit Spielername anlegen",
    "GET /api/sessions/current": "Bestehende Sitzung prüfen und fortsetzen",
    "DELETE /api/sessions/current": "Sitzung beenden",
    "POST /api/game/commands": "Befehl als Text senden",
    "POST /api/game/start": "Spielfigur beim ersten Start anlegen",
    "GET /api/game/view": "Sichtbarer Ausschnitt der Welt",
    "GET /api/realtime": "Live-Benachrichtigungen (Server-Sent Events)",
}

# HTTP status of the global exception handlers, by the kind of endpoint
STATUS_TEXT = {
    200: "OK", 201: "Created", 204: "No Content", 400: "Bad Request", 401: "Unauthorized",
    405: "Method Not Allowed", 409: "Conflict", 429: "Too Many Requests",
    500: "Internal Server Error", 501: "Not Implemented", 503: "Service Unavailable",
}
HTTP_STATUS = {"OK": 200, "CREATED": 201, "NO_CONTENT": 204, "BAD_REQUEST": 400, "UNAUTHORIZED": 401,
               "CONFLICT": 409, "NOT_IMPLEMENTED": 501, "SERVICE_UNAVAILABLE": 503,
               "INTERNAL_SERVER_ERROR": 500, "TOO_MANY_REQUESTS": 429}


def split_params(body: str) -> list[str]:
    """Split a Java parameter list on top-level commas (aware of <>, () and [])."""
    parts, depth, cur = [], 0, ""
    for ch in body:
        if ch in "<([":
            depth += 1
        elif ch in ">)]":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append(cur)
            cur = ""
        else:
            cur += ch
    return parts + [cur]


def java_records() -> dict[str, list[dict]]:
    """Record name -> components (type, name), for every record in the backend."""
    out: dict[str, list[dict]] = {}
    for f in JAVA.rglob("*.java"):
        src = f.read_text(encoding="utf-8")
        for m in re.finditer(r"\brecord\s+(\w+)\s*\(", src):
            depth, k = 1, m.end()
            while depth and k < len(src):
                depth += {"(": 1, ")": -1}.get(src[k], 0)
                k += 1
            body = re.sub(r"@\w+(\([^)]*\))?\s*", "", src[m.end():k - 1])
            fields = []
            for part in split_params(body):
                part = " ".join(part.split())
                if not part:
                    continue
                typ, _, name = part.rpartition(" ")
                fields.append({"name": name, "type": re.sub(r"\bjava\.util\.", "", typ)})
            out.setdefault(m.group(1), fields)
    return out


BODY_EXCEPTIONS = {"HttpMessageNotReadableException", "MethodArgumentNotValidException", "InvalidPlayerNameException"}


def handler_statuses(src: str, has_body: bool) -> list[int]:
    """Error statuses produced by @ExceptionHandler methods in one source file.

    Handlers that only catch request-body errors count only for endpoints with a body.
    """
    codes = set()
    for m in re.finditer(r"@ExceptionHandler\(([^)]*)\)[^{]*\{(.*?)\n    \}", src, re.S):
        caught = set(re.findall(r"(\w+)\.class", m.group(1)))
        if caught and caught <= BODY_EXCEPTIONS and not has_body:
            continue
        body = m.group(2)
        if "badRequest()" in body:
            codes.add(400)
        codes.update(int(c) for c in re.findall(r"status\((\d{3})\)", body))
        codes.update(HTTP_STATUS[c] for c in re.findall(r"HttpStatus\.(\w+)", body) if c in HTTP_STATUS)
        for c in re.findall(r"\berror\((\d{3})", body):
            codes.add(int(c))
    return sorted(codes)


def endpoints() -> list[dict]:
    rows = []
    records = java_records()
    boundary = (JAVA / "api" / "GameBoundaryExceptionHandler.java").read_text(encoding="utf-8")
    game_errors = sorted({HTTP_STATUS[c] for c in re.findall(r"HttpStatus\.(\w+)", boundary) if c in HTTP_STATUS})
    for f in sorted((JAVA / "api").glob("*.java")):
        src = f.read_text(encoding="utf-8")
        base = [""]
        m = re.search(r"@RequestMapping\(\s*(\{[^}]*\}|\"[^\"]*\")", src)
        if m:
            base = re.findall(r'"([^"]*)"', m.group(1))
        for mm in re.finditer(r"@(Get|Post|Put|Delete|Patch)Mapping(\((.*?)\))?\s+public\s+(.+?)\s+(\w+)\((.*?)\)\s*\{(.*?)\n    \}", src, re.S):
            args = mm.group(3) or ""
            sub = re.findall(r'(?:value\s*=\s*)?"(/[^"]*)"', args)
            sub = sub[0] if sub else ""
            path = base[0] + sub
            method = mm.group(1).upper()
            ret, params, body = mm.group(4), mm.group(6), mm.group(7)
            inner = re.fullmatch(r"ResponseEntity<(.+)>", ret)
            response = inner.group(1) if inner else ret
            req = re.search(r"@RequestBody\s+(\w+)", params)
            auth = bool(re.search(r"\.(resolve|resolveHandle|revoke)\(", body))
            success = 201 if "HttpStatus.CREATED" in body else 204 if "noContent()" in body else 200
            errors = set(handler_statuses(src, bool(req)))
            if auth:
                errors.add(401)
            if "/api/game/" in path and path != "/api/game/start":
                errors.update(game_errors)
            if path == "/api/game/start":
                errors.update(game_errors)
            if "status(405)" in body:
                errors.add(405)
            rows.append({
                "method": method,
                "path": path,
                "aliases": [b + sub for b in base[1:]],
                "controller": f.stem,
                "purpose": ENDPOINT_PURPOSE.get(f"{method} {path}", ""),
                "auth": auth,
                "produces": "text/event-stream" if "TEXT_EVENT_STREAM" in args else
                            ("text/plain" if response == "String" else "application/json"),
                "request": {"type": req.group(1), "fields": records.get(req.group(1), [])} if req else None,
                "response": None if response == "Void" else {"type": response, "fields": records.get(response, [])},
                "success": {"code": success, "text": STATUS_TEXT[success]},
                "errors": [{"code": c, "text": STATUS_TEXT.get(c, "")} for c in sorted(errors)],
            })
    return rows


def interfaces() -> list[dict]:
    """Java interfaces of the backend with their abstract methods (for the UML class diagram)."""
    out = []
    for f in sorted(JAVA.rglob("*.java")):
        src = f.read_text(encoding="utf-8")
        m = re.search(r"^public\s+(sealed\s+)?interface\s+(\w+)(<[^>{]*>)?\s*(extends\s+[^{]*?)?(permits\s+([^{]*))?\{", src, re.M)
        if not m:
            continue
        body = src[m.end():]
        methods = []
        for mm in re.finditer(r"^    (?=[A-Za-z])(?!default|static|private|public static|record|enum|class|interface|sealed|throw|return|@)([\w<>\[\], .?]+?)\s+(\w+)\(([^)]*)\)\s*(throws [\w, ]+)?;", body, re.M):
            params = ", ".join(" ".join(p.split()).rpartition(" ")[0] for p in split_params(mm.group(3)) if p.strip())
            methods.append(f"{mm.group(2)}({params}): {' '.join(mm.group(1).split())}")
        permits = [p.strip().split(".")[-1] for p in (m.group(6) or "").split(",") if p.strip()]
        if m.group(1) and not permits:  # sealed without permits: nested subtypes in the same file
            permits = re.findall(rf"(?:record|class|final class)\s+(\w+)[^{{]*\bimplements\b[^{{]*\b{m.group(2)}\b", body)
        out.append({
            "name": m.group(2),
            "package": f.parent.relative_to(JAVA).as_posix().replace("/", "."),
            "sealed": bool(m.group(1)),
            "methods": methods,
            "permits": permits,
            "implementations": sorted({g.parent.relative_to(JAVA).as_posix().replace("/", ".") + "." + g.stem
                                       for g in JAVA.rglob("*.java")
                                       if re.search(rf"\bimplements\b[^{{]*\b{m.group(2)}\b", g.read_text(encoding="utf-8"))
                                       and g.stem != m.group(2)}),
        })
    return out


def parser_commands() -> list[dict]:
    """Phrases the deterministic parser accepts, grouped by command type."""
    src = (JAVA / "command/CommandParser.java").read_text(encoding="utf-8")
    groups: dict[str, list[str]] = {}

    def add(cmd: str, phrases):
        groups.setdefault(cmd, [])
        for p in phrases:
            if p not in groups[cmd]:
                groups[cmd].append(p)

    if 'equals("look")' in src:
        add("Look", ["look"])
    for case, target in re.findall(r'case ([^;]*?) -> Optional\.of\((?:new GameCommand\.(\w+)|Direction\.\w+)', src):
        phrases = re.findall(r'"([^"]+)"', case)
        add(target or "Move", phrases)
    for m in re.finditer(r'new Rule\(List\.of\(([^)]*)\),\s*(.*?)\)\)?[,;]', src, re.S):
        prefixes = [p.strip() + " …" for p in re.findall(r'"([^"]+)"', m.group(1))]
        body = m.group(2)
        t = re.search(r"GameCommand\.(\w+)", body)
        if not t:
            continue  # use/combine have dedicated patterns below
        add(t.group(1), prefixes)
    if "PICK_SOMETHING_UP" in src:
        add("PickUp", ["pick … up"])
    if "useCommand" in src:
        add("UseItem", ["use …", "use … on …", "use … with …"])
    if "combineCommand" in src:
        add("CombineItems", ["combine … with …", "combine … and …"])
    order = ["Look", "Move", "LookAt", "PickUp", "Drop", "Inventory", "UseItem", "CombineItems", "Talk", "Help"]
    return [{"command": c, "phrases": groups[c]} for c in order if c in groups] + \
           [{"command": c, "phrases": p} for c, p in groups.items() if c not in order]


# ------------------------------------------------------------------ database schema
MIGRATIONS = ROOT / "Backend/src/main/resources/db/migration"


def split_top(body: str) -> list[str]:
    parts, depth, cur = [], 0, ""
    for ch in body:
        depth += ch == "("
        depth -= ch == ")"
        if ch == "," and depth == 0:
            parts.append(cur.strip())
            cur = ""
        else:
            cur += ch
    if cur.strip():
        parts.append(cur.strip())
    return parts


def db_schema() -> list[dict]:
    """Tables, columns, primary keys and foreign keys from the Flyway migrations."""
    tables: dict[str, dict] = {}
    for f in sorted(MIGRATIONS.glob("V*.sql"), key=lambda p: int(re.match(r"V(\d+)", p.name).group(1))):
        sql = re.sub(r"--[^\n]*", "", f.read_text(encoding="utf-8"))
        version = re.match(r"(V\d+)", f.name).group(1)
        for m in re.finditer(r"CREATE TABLE (\w+) \((.*?)\);", sql, re.S):
            name, body = m.group(1), m.group(2)
            cols, pk, fks = [], [], []
            for part in split_top(body):
                head = part.split()[0].upper()
                if head == "PRIMARY":
                    pk += [c.strip() for c in re.search(r"\((.*?)\)", part).group(1).split(",")]
                elif head == "FOREIGN":
                    fm = re.search(r"\((.*?)\)\s*REFERENCES (\w+)", part, re.S)
                    fks.append({"columns": [c.strip() for c in fm.group(1).split(",")], "table": fm.group(2)})
                elif head in ("UNIQUE", "CHECK", "CONSTRAINT"):
                    continue
                else:
                    col = part.split()[0]
                    typ = re.match(r"\w+\s+([A-Z]+(?:\([^)]*\))?(?: WITH(?:OUT)? TIME ZONE)?)", part)
                    cols.append({"name": col, "type": typ.group(1).lower() if typ else ""})
                    if "PRIMARY KEY" in part.upper():
                        pk.append(col)
                    r = re.search(r"REFERENCES (\w+)", part)
                    if r:
                        fks.append({"columns": [col], "table": r.group(1)})
            tables[name] = {"name": name, "migration": version, "columns": cols, "pk": pk, "fks": fks}
        for m in re.finditer(r"ALTER TABLE (\w+) ADD CONSTRAINT \w+\s+FOREIGN KEY\s*\((.*?)\)\s*REFERENCES (\w+)", sql, re.S):
            t = tables.get(m.group(1))
            if t:
                t["fks"].append({"columns": [c.strip() for c in m.group(2).split(",")], "table": m.group(3)})
    for t in tables.values():
        t["references"] = sorted({fk["table"] for fk in t["fks"]})
    return list(tables.values())


ERD_AREAS = [
    ("defs", "Räumliche Definitionen aus YAML"),
    ("world", "Gemeinsame Welt: Inhalte, Uhr und Zustand"),
    ("players", "Spieler und Spielstand"),
]


def erd_area(name: str) -> str:
    if name.endswith("_definition"):
        return "defs"
    if name.startswith("player"):
        return "players"
    return "world"


def db_schema_d2(tables: list[dict]) -> str:
    """ER diagram: three areas, PK/FK markers and crow's-foot cardinalities."""
    lines = ["# generated by docs/tools/generate.py from Backend/src/main/resources/db/migration/V*.sql",
             "...@_theme", "direction: down", ""]
    # areas are shown by the header colour, not by containers: containers force detours
    colour = {"defs": "#1F2328", "world": "#1A7F4B", "players": "#57606A"}
    path = {t["name"]: t["name"] for t in tables}
    for key, label in ERD_AREAS:
        lines.append(f"# {label}")
        for t in tables:
            if erd_area(t["name"]) != key:
                continue
            fk_cols = {c for fk in t["fks"] for c in fk["columns"]}
            lines.append(f'{t["name"]}: {{')
            lines.append("  shape: sql_table")
            lines.append(f'  style.fill: "{colour[key]}"')
            for c in t["columns"]:
                cons = [k for k, on in (("primary_key", c["name"] in t["pk"]), ("foreign_key", c["name"] in fk_cols)) if on]
                cons_s = f' {{constraint: [{"; ".join(cons)}]}}' if cons else ""
                typ = re.sub(r"timestamp(?:\(\d\))? with time zone", "timestamptz", c["type"])
                typ = re.sub(r"timestamp(?:\(\d\))? without time zone", "timestamp", typ)
                lines.append(f'  "{c["name"]}": "{typ}"{cons_s}')
            lines.append("}")
    lines.append("")
    # edges grouped by referenced table; links inside one area first, which keeps the routes apart
    order = {t["name"]: i for i, t in enumerate(tables)}
    edges = {}
    for t in tables:
        for fk in t["fks"]:
            if fk["table"] != t["name"]:
                edges.setdefault((fk["table"], t["name"]), set(fk["columns"]) == set(t["pk"]))
    for (parent, child), one_to_one in sorted(
            edges.items(), key=lambda e: (order[e[0][0]], erd_area(e[0][0]) != erd_area(e[0][1]), order[e[0][1]])):
        lines.append(f"{parent} <-> {child}: {{")
        lines.append("  source-arrowhead.shape: cf-one-required")
        lines.append(f'  target-arrowhead.shape: {"cf-one" if one_to_one else "cf-many"}')
        lines.append("}")
    return "\n".join(lines) + "\n"


def interfaces_d2(items: list[dict]) -> str:
    """UML class diagram of the internal Java interfaces, grouped by package."""
    lines = ["# generated by docs/tools/generate.py from the Java interfaces in Backend/src/main/java",
             "...@_theme", "direction: down", "grid-columns: 3", "grid-gap: 40", ""]  # grid cells hold whole packages
    names = {i["name"] for i in items}
    pkgs: dict[str, list[str]] = {}

    def node(pkg: str, name: str) -> str:
        return f'{pkg.replace(".", "_")}.{name}'

    items = [i for i in items if i["methods"]]  # ports only; sealed result types are listed in the text
    names = {i["name"] for i in items}
    for i in items:
        body = [f'  {i["name"]}: {{', "    shape: class"]
        for m in i["methods"]:
            sig, _, ret = m.rpartition("): ")
            body.append(f'    "+{sig})": "{ret}"')
        body.append("  }")
        pkgs.setdefault(i["package"], []).append("\n".join(body))
        # implementations sit next to their interface; another package is named in the label
        for impl in i["implementations"]:
            ipkg, _, iname = impl.rpartition(".")
            label = iname if ipkg == i["package"] else f"{iname}\\n({ipkg})"
            pkgs[i["package"]].append(f'  {iname}: "{label}" {{class: node}}')
    for pkg, body in pkgs.items():
        lines.append(f'{pkg.replace(".", "_")}: "{pkg}" {{')
        lines.append("  class: boundary")
        lines.extend(dict.fromkeys(body))  # blocks, deduplicated
        lines.append("}")
    lines.append("")
    for i in items:
        src = node(i["package"], i["name"])
        for impl in i["implementations"]:
            iname = impl.rpartition(".")[2]
            lines.append(f'{node(i["package"], iname)} -> {src}: {{')
            lines.append("  style.stroke-dash: 4")
            lines.append("  target-arrowhead: {shape: triangle; style.filled: false}")
            lines.append("}")
        # "uses" only inside one package; across packages the signatures say it
        used = {o["name"] for o in items if o["name"] != i["name"] and o["package"] == i["package"]
                and any(re.search(rf"\b{o['name']}\b", m) for m in i["methods"])}
        for n in sorted(used):
            lines.append(f'{src} -> {node(i["package"], n)}: "nutzt" {{style.stroke-dash: 4}}')
    return "\n".join(lines) + "\n"


# ------------------------------------------------------------------ tests and CI
def tests() -> dict:
    be = list((ROOT / "Backend/src/test").rglob("*.java"))
    methods = 0
    containers_ = []
    classes = 0
    for f in be:
        src = f.read_text(encoding="utf-8")
        n = len(re.findall(r"@(?:Test|ParameterizedTest)\b", src))
        if n:
            classes += 1
            methods += n
            if "Testcontainers" in src or "PostgreSQLContainer" in src:
                containers_.append(f.stem)
    fe_dir = ROOT / "Frontend/tests"
    fe = [p for p in fe_dir.rglob("*") if p.suffix in (".ts", ".tsx", ".js", ".mjs")] if fe_dir.exists() else []
    pkg = json.loads((ROOT / "Frontend/package.json").read_text(encoding="utf-8"))
    return {
        "backend_classes": classes, "backend_methods": methods,
        "backend_testcontainers": sorted(containers_),
        "frontend_files": len(fe),
        "frontend_scripts": sorted(k for k in pkg.get("scripts", {}) if k.startswith("test")),
    }


def ci() -> dict:
    wf = yaml.safe_load((ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8"))
    on = wf.get(True, wf.get("on", {}))
    jobs = []
    for name, job in wf["jobs"].items():
        needs = job.get("needs", [])
        needs = [needs] if isinstance(needs, str) else needs
        matrix = [i.get("name") for i in (job.get("strategy", {}).get("matrix", {}).get("include") or [])]
        steps = [st.get("name") for st in job.get("steps", []) if st.get("name")]
        jobs.append({"name": name, "needs": needs, "matrix": matrix, "steps": steps, "if": job.get("if", "")})
    try:
        tags = subprocess.run(["git", "-C", str(ROOT), "tag", "-l", "v[0-9]*", "--sort=-v:refname"],
                              capture_output=True, text=True).stdout.split()
    except FileNotFoundError:
        tags = []
    # container builds have no Git history; the workflow passes the version instead
    latest = tags[0] if tags else os.environ.get("DOCS_VERSION", "")
    dwf = yaml.safe_load((ROOT / ".github/workflows/docs.yml").read_text(encoding="utf-8"))
    don = dwf.get(True, dwf.get("on", {}))
    docs = {"name": dwf.get("name", ""), "triggers": sorted(don.keys()),
            "after": (don.get("workflow_run") or {}).get("workflows", [])}
    return {"name": wf.get("name", ""), "triggers": sorted(on.keys()) if isinstance(on, dict) else [],
            "jobs": jobs, "latest_tag": latest, "docs": docs}


# ------------------------------------------------------------------ implementation status
STATUS_FILE = ROOT / "docs/status.yaml"


def status() -> list[dict]:
    data = yaml.safe_load(STATUS_FILE.read_text(encoding="utf-8"))
    missing = []
    for e in data:
        assert e["status"] in ("done", "partial", "planned"), f"status.yaml: {e['id']} has invalid status"
        for path in e.get("evidence") or []:
            if not (ROOT / path).exists():
                missing.append(f"{e['id']}: {path}")
    if missing:
        raise SystemExit("status.yaml verweist auf fehlende Dateien:\n  " + "\n  ".join(missing))
    return data


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    reqs = parse_requirements()
    (OUT / "requirements.json").write_text(json.dumps(reqs, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "stats.json").write_text(json.dumps(stats(reqs), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "commands.json").write_text(json.dumps(commands(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "config.json").write_text(json.dumps(config(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "versions.json").write_text(json.dumps(versions(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "containers.json").write_text(json.dumps(containers(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "k8s.json").write_text(json.dumps(k8s(), ensure_ascii=False, indent=2), encoding="utf-8")
    deps = package_deps()
    pk = packages()
    for row in pk:
        row["depends_on"] = deps.get(row["name"], [])
    (OUT / "packages.json").write_text(json.dumps(pk, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "endpoints.json").write_text(json.dumps(endpoints(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "interfaces.json").write_text(json.dumps(interfaces(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "uml-interfaces.d2").write_text(interfaces_d2(interfaces()), encoding="utf-8")
    (OUT / "parser.json").write_text(json.dumps(parser_commands(), ensure_ascii=False, indent=2), encoding="utf-8")
    schema = db_schema()
    (OUT / "db-schema.json").write_text(json.dumps(schema, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "db-schema.d2").write_text(db_schema_d2(schema), encoding="utf-8")
    (OUT / "tests.json").write_text(json.dumps(tests(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "ci.json").write_text(json.dumps(ci(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "status.json").write_text(json.dumps(status(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "world-tiles.d2").write_text(world_tiles_d2(), encoding="utf-8")
    (OUT / "entity-world.d2").write_text(entity_model_d2(
        ["World", "Room", "Tile", "Connection", "Item", "Object"],
        [("World", "Tile", "startTileKey"), ("Room", "Tile", "1..*"), ("Room", "Connection", "1..*"),
         ("Connection", "Tile", "from / to"), ("Item", "Tile", "initialTileKey"), ("Object", "Tile", "tileKey")],
        direction="down",
    ), encoding="utf-8")
    (OUT / "entity-story.d2").write_text(entity_model_d2(
        ["NPC", "Dialog", "DialogNode", "Schedule", "Event", "Quest", "Objective", "Recipe"],
        [("NPC", "Dialog", "dialogKey"), ("NPC", "Schedule", "scheduleKey"), ("Dialog", "DialogNode", "1..*"),
         ("Quest", "Objective", "1..*"), ("Objective", "NPC", "targetKey"), ("Recipe", "Item", "input / result"),
         ("Event", "Item", "triggerConfig.itemKey"), ("Schedule", "Room", "roomKey")],
        ghosts=["Item", "Room"], direction="down",
    ), encoding="utf-8")
    print(f"generated {len(list(OUT.iterdir()))} files in {rel(OUT)}")


if __name__ == "__main__":
    main()
