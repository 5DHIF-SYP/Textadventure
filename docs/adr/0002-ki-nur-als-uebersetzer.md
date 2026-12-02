# ADR-0002: KI deutet, Game Logic entscheidet

- **Status:** Angenommen
- **Datum:** 2026-11-18
- **Quelle:** `AGENTS.md`, `Project_Overview.md`, Anforderung `E14-01`

## Kontext

Spielende schreiben freie Texte. Eine KI soll sie verstehen (`E01`). Gleichzeitig darf keine Eingabe die Spielregeln umgehen (`NFR-06`).

## Entscheidung

Die KI ändert nie direkt den Spielstand. Sie liefert genau eine strukturierte Aktion nach dem Schema in `actions.yaml`. Das Backend prüft Schema, Keys, Sichtbarkeit und Rechte und führt nur gültige Aktionen aus.

## Alternativen

- Die KI schreibt den Spielstand selbst.
- Nur ein deterministischer Parser ohne KI.

## Konsequenzen

- Das Spiel bleibt nachvollziehbar; Prompt-Injection erzeugt keine unerlaubte Aktion.
- Fällt die KI aus, bleibt der Spielstand unverändert und die Spielfigur erhält eine Meldung.
- KI-Antworten gelten als nicht vertrauenswürdige Eingabe mit Größenlimit, Timeout und Schemaprüfung.
