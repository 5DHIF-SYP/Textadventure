# Gestaltung

Alle Werte sind als Tokens in `brand.typ` hinterlegt. Die Diagramme übernehmen dieselben Farben über `tools/d2theme.py`.

## Name und Signet

- Name: **Answer Key**
- Signet: Prompt `>_` in Akzentfarbe auf Terminal-Hintergrund, quadratisch mit abgerundeten Ecken

## Farben

| Rolle | Wert | Einsatz |
|---|---|---|
| Text | `#1F2328` | Fließtext, Überschriften |
| Schiefer | `#57606A` | Kopf- und Fußzeile, Tabellenköpfe, Bildunterschriften |
| Haarlinie | `#D0D7DE` | Linien, Tabellenrahmen |
| Fläche | `#F6F8FA` | Code-Blöcke, Hinweisboxen |
| Terminal | `#0D1117` / `#E6EDF3` | nur Spieltexte |
| Akzent | `#1A7F4B` (Text), `#2DA160` (Fläche) | Kapitelnummern, Links, Hervorhebungen |

Der Akzent ist aus dem Grün des Frontends abgeleitet (`Frontend/src/index.css`, `#C8F7C5` auf `#0D0F0D`) und für den Druck abgedunkelt, sodass Text auf Weiß einen Kontrast von mindestens 4,5 : 1 hat.

Statusfarben der Boxen: Hinweis `#2F8F5B`, Tipp `#3B6EA8`, Achtung `#B58100`, Gefahr `#B4373C`. Jede Box trägt zusätzlich ein Textlabel.

## Schriften

- Text: Inter 10,5 pt; Überschriften: Inter Display (24 / 16 / 12,5 pt)
- Code, Befehle, Spieltexte: JetBrains Mono, etwa 8,8 pt
- Beide Schriften stehen unter der SIL Open Font License und liegen in `assets/fonts/`.

## Seite

A4 hochformatig, einseitig, 22 mm Rand, 8-pt-Raster. Keine Schatten oder Verläufe. Terminal-Optik nur für Spieltexte und die Titelseite.
