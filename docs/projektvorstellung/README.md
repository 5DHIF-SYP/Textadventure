# Projektvorstellung

Kurze, von Hand gestaltete Vorstellung des Projekts (13 Seiten). Sie nutzt dasselbe Template und dieselben Diagramme wie die technische Dokumentation, enthält aber eigene Grafiken und eine eigene Gliederung.

| Datei | Inhalt |
|---|---|
| `answer-key-projektvorstellung-v1.0.0.pdf` | fertiges Dokument |
| `projektvorstellung.typ` | Quelle |

**Nichts davon passiert automatisch.** Weder `make docs` noch der CI-Workflow bauen die Projektvorstellung. Ändert sich das Projekt, wird die Quelle bewusst überarbeitet und das PDF neu erzeugt und committet:

```bash
make overview     # → docs/projektvorstellung/answer-key-projektvorstellung-v<version>.pdf
```

`make overview` baut dabei zuerst die Dokumentation, weil Diagramme und Kennzahlen von dort kommen.
