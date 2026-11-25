#!/usr/bin/env python3
"""Generate documentation data directly from code and content.

Outputs (all into docs/generated/, which is not versioned):
  stats.json         key figures (content, requirements, tests, story)
  commands.json      command reference derived from Story/content-yaml/actions.yaml
  config.json        configuration parameters (Spring, Compose, nginx, Vite, world)
  requirements.json  all requirement rows from functional-requirements.md
  world-tiles.d2     tile map of every room in rooms.yaml
  entity-model.d2    entity model derived from the content YAML files

Usage: python docs/tools/generate.py   (run from anywhere)
"""
from __future__ import annotations

import json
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


# ------------------------------------------------------------------ tests
def count_tests() -> dict:
    files = list((ROOT / "Backend" / "src" / "test").rglob("*.java"))
    n = sum(len(re.findall(r"@Test\b", f.read_text(encoding="utf-8"))) for f in files)
    return {"backend_test_methods": n, "backend_test_files": len(files)}


def count_loc() -> dict:
    def loc(paths):
        total = 0
        for p in paths:
            total += sum(1 for l in p.read_text(encoding="utf-8").splitlines() if l.strip())
        return total
    java = list((ROOT / "Backend" / "src").rglob("*.java"))
    ts = [p for p in (ROOT / "Frontend" / "src").rglob("*") if p.suffix in (".ts", ".tsx")]
    yml = list(CONTENT.glob("*.yaml"))
    return {"java": loc(java), "typescript": loc(ts), "yaml": loc(yml)}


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
        "tests": count_tests(),
        "loc": count_loc(),
    }


# ------------------------------------------------------------------ commands
# Example phrases are taken from functional-requirements.md and Project_Overview.md.
EXAMPLES = {
    "LOOK": ("look", "E04-01"),
    "LOOK_AT": ("look at blackboard", "E04-02"),
    "MOVE": ("„Ich gehe nach rechts“ → MOVE EAST", "E01-03"),
    "PICK_UP": ("take chalk", "E04-05"),
    "DROP": ("drop chalk", "E04-05"),
    "USE_ITEM": ("use key on door", "E05-06"),
    "COMBINE_ITEMS": ("COMBINE flashlight battery", "E01-02"),
    "TALK": ("talk to teacher", "E06-02"),
    "START_QUEST": ("start quest find-chalk", "E09-03"),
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
    "server.shutdown": ("Enum", "Laufende Anfragen beim Herunterfahren fertig bearbeiten"),
    "spring.lifecycle.timeout-per-shutdown-phase": ("Dauer", "Höchstdauer des geordneten Herunterfahrens"),
    "management.endpoints.web.exposure.include": ("Liste", "Nach außen freigegebene Actuator-Endpunkte"),
    "management.endpoint.health.probes.enabled": ("Boolean", "Liveness- und Readiness-Probes aktivieren"),
    "SPRING_DATASOURCE_URL": ("JDBC-URL", "Verbindung zur PostgreSQL-Datenbank"),
    "SPRING_DATASOURCE_USERNAME": ("String", "Datenbank-Benutzer"),
    "SPRING_DATASOURCE_PASSWORD": ("Secret", "Datenbank-Passwort (über Umgebung/Secret setzen)"),
    "SPRING_PROFILES_ACTIVE": ("String", "Aktives Spring-Profil"),
    "POSTGRES_DB": ("String", "Name der Datenbank"),
    "POSTGRES_USER": ("String", "Datenbank-Benutzer des Containers"),
    "POSTGRES_PASSWORD": ("Secret", "Datenbank-Passwort des Containers"),
    "BACKEND_URL": ("URL", "Ziel, an das nginx /api weiterleitet"),
    "NGINX_LOCAL_RESOLVERS": ("Liste", "DNS-Resolver für die Backend-Adresse"),
    "NGINX_ENTRYPOINT_LOCAL_RESOLVERS": ("Flag", "DNS-Resolver des Containers an nginx übergeben"),
    "JAVA_OPTS": ("String", "JVM-Optionen im Backend-Container"),
    "gameTime.startDateTime": ("ISO-Datum", "Startzeitpunkt der Spielzeit"),
    "gameTime.realSecondsPerGameMinute": ("Zahl", "Echtzeit-Sekunden pro Spielminute (Zeitraffer)"),
    "startTileKey": ("Key", "Startkachel neuer Spieler"),
}


def config() -> list[dict]:
    rows = []
    for r in parse_properties(ROOT / "Backend/src/main/resources/application.properties"):
        t, p = CONFIG_PURPOSE.get(r["key"], ("", r["comment"]))
        rows.append({"group": "Backend", "key": r["key"], "default": r["default"], "type": t, "purpose": p, "source": r["source"]})

    for compose in ("Backend/docker-compose.yml", "compose.yaml"):
        doc = yaml.safe_load((ROOT / compose).read_text(encoding="utf-8"))
        for svc_name, svc in doc.get("services", {}).items():
            for k, v in (svc.get("environment") or {}).items():
                if k in {r["key"] for r in rows}:
                    continue
                t, p = CONFIG_PURPOSE.get(k, ("", ""))
                secret = t == "Secret"
                rows.append({"group": "Container", "key": k, "default": "(Secret)" if secret else str(v),
                             "type": t, "purpose": p, "source": f"{compose} · {svc_name}"})

    fe_docker = (ROOT / "Frontend/Dockerfile").read_text(encoding="utf-8")
    for k, v in re.findall(r"^ENV\s+(\w+)=?\s*\"?([^\"\n]*)\"?", fe_docker, re.M):
        t, p = CONFIG_PURPOSE.get(k, ("", ""))
        rows.append({"group": "Frontend", "key": k, "default": v.strip(), "type": t, "purpose": p, "source": "Frontend/Dockerfile"})
    be_docker = (ROOT / "Backend/Dockerfile").read_text(encoding="utf-8")
    for k, v in re.findall(r"^ENV\s+(\w+)=\"([^\"]*)\"", be_docker, re.M):
        t, p = CONFIG_PURPOSE.get(k, ("", ""))
        rows.append({"group": "Backend", "key": k, "default": v, "type": t, "purpose": p, "source": "Backend/Dockerfile"})

    world = load("world")
    for k in ("startTileKey",):
        t, p = CONFIG_PURPOSE[k]
        rows.append({"group": "Spielwelt", "key": k, "default": world[k], "type": t, "purpose": p, "source": "Story/content-yaml/world.yaml"})
    for k, v in world["gameTime"].items():
        t, p = CONFIG_PURPOSE.get("gameTime." + k, ("", ""))
        rows.append({"group": "Spielwelt", "key": "gameTime." + k, "default": str(v), "type": t, "purpose": p, "source": "Story/content-yaml/world.yaml"})
    return rows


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
        for t in sorted(room["tiles"], key=lambda t: (t["y"], t["x"])):
            here = []
            here += [f'■ {o["name"]}' for o in objects if o.get("tileKey") == t["key"]]
            here += [f'◆ {i["name"]}' for i in items if i.get("initialTileKey") == t["key"]]
            here += [f'● {n["name"]}' for n in npcs if n.get("initialTileKey") == t["key"]]
            label = f'{t["key"]}\\n({t["x"]}, {t["y"]}, {t["z"]})'
            if here:
                label += "\\n" + "\\n".join(here)
            cls = "tile-start" if t["key"] == world["startTileKey"] else "tile"
            lines.append(f'  {q(t["key"])}: "{label}" {{ class: {cls} }}')
        for c in room.get("connections", []):
            door = c.get("doorKey")
            style = "door" if door else "passage"
            lbl = c["direction"] + (f' · Tür {door}' if door else "")
            lines.append(f'  {q(c["fromTileKey"])} -> {q(c["toTileKey"])}: "{lbl}" {{ class: {style} }}')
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
    wrapper = (ROOT / "Backend/.mvn/wrapper/maven-wrapper.properties").read_text(encoding="utf-8")
    mvn = re.search(r"apache-maven-([\d.]+)-bin", wrapper).group(1)
    rows.append({"tool": "Maven (über Wrapper)", "version": mvn, "source": "Backend/.mvn/wrapper/maven-wrapper.properties"})
    pkg = json.loads((ROOT / "Frontend/package.json").read_text(encoding="utf-8"))
    deps = {**pkg.get("dependencies", {}), **pkg.get("devDependencies", {})}
    for name, label in (("react", "React"), ("typescript", "TypeScript"), ("vite", "Vite"), ("oxlint", "oxlint")):
        rows.append({"tool": label, "version": deps[name], "source": "Frontend/package.json"})
    wf = (ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8")
    node = re.search(r'node-version:\s*"?(\d+)', wf).group(1)
    rows.append({"tool": "Node.js", "version": node, "source": ".github/workflows/release.yml"})
    for f in ("Backend/Dockerfile", "Frontend/Dockerfile", "Backend/docker-compose.yml"):
        for img in re.findall(r"(?:FROM|image:)\s+([\w./-]+:[\w.-]+)", (ROOT / f).read_text(encoding="utf-8")):
            rows.append({"tool": "Image " + img.split(":")[0], "version": img.split(":")[1], "source": f})
    return rows


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    reqs = parse_requirements()
    (OUT / "requirements.json").write_text(json.dumps(reqs, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "stats.json").write_text(json.dumps(stats(reqs), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "commands.json").write_text(json.dumps(commands(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "config.json").write_text(json.dumps(config(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "versions.json").write_text(json.dumps(versions(), ensure_ascii=False, indent=2), encoding="utf-8")
    (OUT / "world-tiles.d2").write_text(world_tiles_d2(), encoding="utf-8")
    (OUT / "entity-world.d2").write_text(entity_model_d2(
        ["World", "Room", "Tile", "Connection", "Item", "Object"],
        [("World", "Tile", "startTileKey"), ("Room", "Tile", "1..*"), ("Room", "Connection", "1..*"),
         ("Connection", "Tile", "from / to"), ("Item", "Tile", "initialTileKey"), ("Object", "Tile", "tileKey")],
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
