// Brand tokens for the "Answer Key" documentation.
// Every colour, size and spacing value used by the template is defined here.

// ---------------------------------------------------------------- colours
#let ink        = rgb("#1F2328")   // body text, headings
#let slate      = rgb("#57606A")   // header/footer, table heads, captions
#let muted      = rgb("#6E7781")   // secondary text
#let hairline   = rgb("#D0D7DE")   // rules, table lines, borders
#let surface    = rgb("#F6F8FA")   // code blocks, info boxes
#let paper      = white

// Terminal colours (game transcripts only)
#let term-bg    = rgb("#0D1117")
#let term-fg    = rgb("#E6EDF3")
#let term-dim   = rgb("#8B949E")

// Accent, derived from the frontend's phosphor green (Frontend/src/index.css).
// `accent` is used for text and thin rules (contrast at least 4.5:1 on white),
// `accent-fill` for areas, `accent-on-dark` on the terminal background.
#let accent         = rgb("#1A7F4B")
#let accent-fill    = rgb("#2DA160")
#let accent-on-dark = rgb("#7EE2A8")
#let accent-tint    = rgb("#EAF6EF")

// Muted status colours for boxes (bar colour, tint).
#let status = (
  note:     (bar: rgb("#2F8F5B"), tint: rgb("#EEF7F1"), label: "Hinweis"),
  tip:      (bar: rgb("#3B6EA8"), tint: rgb("#EEF3FA"), label: "Tipp"),
  warning:  (bar: rgb("#B58100"), tint: rgb("#FBF5E4"), label: "Achtung"),
  danger:   (bar: rgb("#B4373C"), tint: rgb("#FBEEEE"), label: "Gefahr"),
  decision: (bar: ink,            tint: surface,        label: "Entscheidung"),
)

// ---------------------------------------------------------------- type
#let font-sans    = ("Inter",)
#let font-display = ("Inter Display", "Inter")
#let font-mono    = ("JetBrains Mono",)

#let size-body    = 10.5pt
#let size-small   = 9pt
#let size-code    = 8.8pt
#let size-h1      = 24pt
#let size-h2      = 16pt
#let size-h3      = 12.5pt

// ---------------------------------------------------------------- grid
#let grid-unit = 8pt
#let g(n) = n * grid-unit

// ---------------------------------------------------------------- page
#let margin = 22mm   // single-sided print

// ---------------------------------------------------------------- project
#let project = (
  name:      "Answer Key",
  slug:      "answer-key",
  subtitle:  "Technische Dokumentation",
  scope:     "Zielarchitektur und Spielkonzept",
  authors:   ("Jahrgang DHIF22 · SYP-Unterricht",),
  leads:     ("Julian Gruber", "Marcel Braunstein"),
  teams:     ("Frontend", "Backend", "Game Logic", "Story"),
  repo:      "https://github.com/5DHIF-SYP/Textadventure",
  keywords:  ("Textadventure", "Spring Boot", "React", "YAML", "Spielkonzept", "Architektur"),
)
