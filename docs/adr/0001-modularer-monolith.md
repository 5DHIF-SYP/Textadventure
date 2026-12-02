# ADR-0001: Modularer Spring-Boot-Monolith

- **Status:** Angenommen
- **Datum:** 2026-11-18
- **Quelle:** `AGENTS.md`, Abschnitt „Core architectural direction“

## Kontext

Das Backend trägt die gesamte Spiellogik, die Persistenz und die KI-Anbindung. Vier Teams arbeiten parallel daran.

## Entscheidung

Das Backend ist ein einzelner Spring-Boot-Dienst mit Java 21. Fachliche Pakete wie `command`, `domain` und `persistence` trennen die Zuständigkeiten.

## Alternativen

- Microservices je Fachbereich
- Zusätzliche Queues oder Message-Broker

## Konsequenzen

- Ein Deployment-Artefakt und eine Transaktionsgrenze für den Spielstand.
- Paketgrenzen müssen im Code-Review gehalten werden.
- Queues oder Broker kommen nur bei einer konkreten Anforderung hinzu.
