# ADR-0003: Inhalte als YAML mit stabilen Keys

- **Status:** Angenommen
- **Datum:** 2026-11-18
- **Quelle:** `AGENTS.md`, `Story/content-yaml/README.md`, Anforderung `E12-05`

## Kontext

Das Story-Team soll Inhalte ohne Programmieren beitragen (`E12-05`). Neue Räume, Items, NPCs, Quests und Events dürfen keine Schemaänderung erfordern (`E12-02`).

## Entscheidung

Statische Inhalte liegen als YAML in `Story/content-yaml/`. Stabile Keys verbinden die Dateien. Beim Start validiert das Backend die Dateien und gleicht definitionseigene Felder per Upsert mit PostgreSQL ab.

## Alternativen

- Inhalte als Java-Konstanten
- Import über JSON- oder SQL-Seeds

## Konsequenzen

- Inhalte lassen sich per Pull Request prüfen und versionieren.
- Laufzeitdaten wie Position, Inventar und Quest-Fortschritt bleiben bei jedem Neustart erhalten.
- Umbenannte oder gelöschte Keys brauchen eine ausdrückliche Migration.
