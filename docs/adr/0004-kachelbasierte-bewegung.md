# ADR-0004: Kachelbasierte Bewegung

- **Status:** Angenommen
- **Datum:** 2026-11-18
- **Quelle:** `functional-requirements.md` (`E02`), `AGENTS.md`

## Kontext

Die Welt besteht aus Räumen mit Objekten und NPCs (`E03-01`). Die Anforderungen verlangen zugleich eine Bewegung in einzelnen Schritten (`E02-01` bis `E02-06`).

## Entscheidung

Die Welt besteht aus Kacheln. Die Spielfigur bewegt sich je Befehl um eine Kachel nach Norden, Osten, Süden oder Westen. Ein Raum umfasst eine oder mehrere Kacheln.

## Alternativen

- Bewegung von Raum zu Raum (für die erste Version ausgeschlossen, `E02-07`)

## Konsequenzen

- Die Game Logic prüft vor jedem Schritt, ob die Zielkachel existiert, begehbar, frei und nicht blockiert ist (`E02-04`).
- Raumbeschreibungen und Zugangsregeln hängen an Räumen, die Position an Kacheln.
