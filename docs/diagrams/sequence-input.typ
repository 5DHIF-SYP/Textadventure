// Sequence of one player input, from the keyboard to the database.
// Drawn in Typst instead of D2 to keep the labels readable on A4.
#import "../template/brand.typ": *

#let actors = ("Spieler", "Frontend", "Backend-API", "Parser", "KI-Adapter", "Game Logic", "Datenbank")
// (from, to, label, highlight)
#let messages = (
  (0, 1, [„nach rechts“], false),
  (1, 2, [Befehlstext], false),
  (2, 3, [Text prüfen], false),
  (3, 4, [nicht erkannt], false),
  (4, 3, [`MOVE EAST`], true),
  (3, 5, [typisierte Aktion], true),
  (5, 6, [Zielkachel lesen], false),
  (6, 5, [begehbar, frei], false),
  (5, 6, [Position speichern], true),
  (5, 2, [Ergebnis + Raumbeschreibung], false),
  (2, 1, [Antwort], false),
  (1, 0, [Raumbeschreibung], false),
)

#let sequence-input() = layout(size => {
  let n = actors.len()
  let w = size.width
  let col = w / n
  let x(i) = col * i + col / 2
  let head-h = 22pt
  let row = 21pt
  let top = head-h + 10pt
  let h = top + row * messages.len() + 8pt
  box(width: w, height: h, {
    for (i, a) in actors.enumerate() {
      place(dx: x(i) - col / 2 + 2pt, dy: 0pt, box(
        width: col - 4pt, height: head-h, radius: 4pt,
        fill: if a == "Game Logic" { accent-tint } else { white },
        stroke: if a == "Game Logic" { 1pt + accent } else { 0.7pt + slate },
        align(center + horizon, text(size: 7.5pt, weight: 600, fill: ink, a)),
      ))
      place(line(start: (x(i), head-h), end: (x(i), h), stroke: (paint: hairline, thickness: 0.7pt, dash: "dashed")))
    }
    for (k, m) in messages.enumerate() {
      let (a, b, label, hi) = m
      let y = top + row * k + row * 0.62
      let c = if hi { accent } else { slate }
      let x1 = x(a)
      let x2 = x(b)
      place(line(start: (x1, y), end: (x2, y), stroke: 0.8pt + c))
      let dir = if x2 > x1 { -1 } else { 1 }
      place(polygon(fill: c, (x2, y), (x2 + dir * 4.5pt, y - 2.2pt), (x2 + dir * 4.5pt, y + 2.2pt)))
      // labels may extend beyond short arrows; they never wrap
      let lw = calc.max(calc.abs(x2 - x1), col * 2.2)
      let mid = (x1 + x2) / 2
      place(dx: mid - lw / 2, dy: y - 10pt, box(width: lw, align(center, text(size: 6.8pt, fill: if hi { accent } else { slate }, label))))
    }
  })
})
