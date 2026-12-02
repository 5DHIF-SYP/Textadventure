// Page layout, typography and global show rules.
#import "brand.typ": *

// Build metadata, injected by the build script via --input.
#let meta = (
  version: sys.inputs.at("version", default: "0.0.0-dev"),
  commit:  sys.inputs.at("commit", default: "unbekannt"),
  date:    sys.inputs.at("date", default: datetime.today().display("[year]-[month]-[day]")),
)

// Chapter numbering: the main part starts at chapter 0 (Executive Summary).
#let chapter-numbering = (..n) => {
  let p = n.pos()
  p.at(0) = p.at(0) - 1
  p.map(str).join(".")
}
#let appendix-numbering = "A.1"

// Figure/table/listing numbers are prefixed with the chapter number.
#let chapter-prefix(loc) = {
  let h = query(heading.where(level: 1).before(loc))
  if h.len() == 0 { return none }
  let last = h.last()
  if last.numbering == none { return none }
  numbering(last.numbering, ..counter(heading).at(last.location())).split(".").first()
}

#let fig-number-at(el) = {
  let loc = el.location()
  let c = chapter-prefix(loc)
  let n = counter(figure.where(kind: el.kind)).at(loc).first()
  if c == none { str(n) } else { c + "." + str(n) }
}

#let fig-numbering = n => context {
  let c = chapter-prefix(here())
  if c == none { str(n) } else { c + "." + str(n) }
}

// Is a level-1 heading placed on the current page?
#let chapter-starts-here() = {
  let p = here().page()
  query(heading.where(level: 1)).any(h => h.location().page() == p)
}

#let current-chapter() = {
  let before = query(heading.where(level: 1).before(here()))
  if before.len() == 0 { return none }
  let hd = before.last()
  if hd.numbering != none {
    [#numbering(hd.numbering, ..counter(heading).at(hd.location())) #h(4pt) #hd.body]
  } else { hd.body }
}

// ---------------------------------------------------------------- main
#let doc(body) = {
  set document(
    title: project.name + " – " + project.subtitle,
    author: project.authors + project.leads,
    description: project.subtitle + ": " + project.scope + ". Version " + meta.version + ", Commit " + meta.commit + ".",
    keywords: project.keywords,
  )

  set text(
    font: font-sans, size: size-body, fill: ink,
    lang: "de", region: "AT",
    hyphenate: true,
    number-type: "lining",
  )
  set par(leading: 0.72em, spacing: 1.15em, justify: false)

  set page(
    paper: "a4",
    margin: (x: margin, top: margin + 6mm, bottom: margin + 4mm),
    header-ascent: 40%,
    footer-descent: 40%,
    header: context {
      if here().page() <= 1 or chapter-starts-here() { return }
      set text(size: 8pt, fill: slate)
      grid(
        columns: (1fr, auto),
        current-chapter(),
        text(weight: 600, project.name),
      )
      v(-5pt)
      line(length: 100%, stroke: 0.5pt + hairline)
    },
    footer: context {
      if here().page() <= 1 { return }
      set text(size: 8pt, fill: slate)
      grid(
        columns: (1fr, auto),
        [Seite #counter(page).display() von #counter(page).final().first()],
        [#project.name · v#meta.version],
      )
    },
  )

  // ------------------------------------------------------------ headings
  set heading(numbering: none)
  show heading: set text(font: font-display, fill: ink)
  show heading: set block(sticky: true)
  // Narrow columns read better without hyphenation.
  show grid: set text(hyphenate: false)

  show heading.where(level: 1): it => {
    pagebreak(weak: true)
    counter(figure.where(kind: image)).update(0)
    counter(figure.where(kind: table)).update(0)
    counter(figure.where(kind: raw)).update(0)
    counter(figure.where(kind: "transcript")).update(0)
    set par(justify: false)
    if it.numbering != none {
      let num = counter(heading).display(it.numbering)
      block(above: 0pt, below: g(1.5), {
        text(font: font-display, size: 56pt, weight: 800, fill: accent-fill, tracking: -0.02em)[#if num.len() == 1 and num.match(regex("^\d$")) != none [0]#num]
      })
      block(below: g(2.5), text(size: size-h1, weight: 700, tracking: -0.01em, it.body))
    } else {
      block(above: 0pt, below: g(3), {
        line(length: g(4), stroke: 2.5pt + accent-fill)
        v(g(1.5))
        text(size: size-h1, weight: 700, tracking: -0.01em, it.body)
      })
    }
  }

  show heading.where(level: 2): it => block(above: 24pt, below: g(1.5), sticky: true, {
    set text(size: size-h2, weight: 700, tracking: -0.005em)
    if it.numbering != none {
      text(fill: accent)[#counter(heading).display(it.numbering)]
      h(10pt)
    }
    it.body
  })

  show heading.where(level: 3): it => block(above: 16pt, below: g(1), sticky: true, {
    set text(size: size-h3, weight: 600)
    if it.numbering != none {
      text(fill: slate)[#counter(heading).display(it.numbering)]
      h(8pt)
    }
    it.body
  })

  // Level 4: unnumbered run-in style intermediate heading.
  show heading.where(level: 4): it => block(above: 12pt, below: 6pt, sticky: true,
    text(font: font-sans, size: 10.5pt, weight: 700, it.body))

  // ------------------------------------------------------------ text elements
  show link: set text(fill: accent)
  show raw.where(block: false): it => box(
    fill: surface, inset: (x: 3pt, y: 0pt), outset: (y: 2.5pt), radius: 2pt,
    text(font: font-mono, size: 0.88em, fill: ink, it),
  )
  set raw(theme: "muted.tmTheme")
  show strong: set text(weight: 600)
  set list(marker: text(fill: accent-fill)[•], indent: 2pt, body-indent: 8pt, spacing: 0.75em)
  set enum(indent: 2pt, body-indent: 8pt, spacing: 0.75em, numbering: n => text(fill: accent, weight: 600, str(n) + "."))
  set terms(separator: [: ], hanging-indent: 12pt)

  // ------------------------------------------------------------ tables
  set table(
    stroke: (x, y) => (
      top: if y == 0 { 0.8pt + ink } else if y == 1 { 0.6pt + slate } else { 0.4pt + hairline },
      bottom: 0.8pt + ink,
      left: none, right: none,
    ),
    inset: (x: 6pt, y: 6pt),
    fill: (x, y) => if y == 0 { surface },
    align: left + horizon,
  )
  show table.cell.where(y: 0): set text(weight: 600, fill: slate, size: 8.5pt)
  show table: set text(size: 9.2pt, hyphenate: false)
  show table: set par(leading: 0.55em, justify: false)

  // ------------------------------------------------------------ figures
  set figure(numbering: fig-numbering, gap: g(1.25))
  set figure.caption(separator: [: ])
  show figure.where(kind: table): set figure.caption(position: top)
  show figure.caption: it => {
    set text(size: size-small, fill: slate)
    set par(justify: false)
    // a caption above its content (tables) never stays alone at a page end
    block(width: 100%, sticky: it.position == top, align(left)[
      #text(weight: 600, fill: ink)[#it.supplement #context it.counter.display(it.numbering)]#it.separator#it.body
    ])
  }
  show figure: set block(above: g(2.5), below: g(2.5), breakable: true)
  // keep caption and body of images, listings and transcripts together
  show figure.where(kind: image): set block(breakable: false)
  show figure.where(kind: raw): set block(breakable: false)
  show figure.where(kind: "transcript"): set block(breakable: false)
  show figure: set align(left)

  // ------------------------------------------------------------ references
  // Heading refs read "4.2, S. 18" and are clickable.
  show ref: it => {
    let el = it.element
    if el != none and el.func() == heading and el.numbering != none {
      let loc = el.location()
      let num = numbering(el.numbering, ..counter(heading).at(loc))
      let pg = counter(page).at(loc).first()
      link(loc, text(fill: accent)[#if el.level == 1 [Kap.~] else []#num, S.~#pg])
    } else if el != none and el.func() == heading {
      let loc = el.location()
      link(loc, text(fill: accent)[„#el.body“, S.~#counter(page).at(loc).first()])
    } else if el != none and el.func() == figure {
      link(el.location(), text(fill: accent)[#el.supplement~#fig-number-at(el)])
    } else {
      text(fill: accent, it)
    }
  }

  // ------------------------------------------------------------ outline
  show outline.entry.where(level: 1): it => {
    if it.element.func() != heading {
      return block(above: 5pt, below: 5pt, link(it.element.location(), grid(
        columns: (22mm, 1fr, auto), column-gutter: 4pt,
        text(size: 9pt, weight: 600, fill: ink)[#it.element.supplement #fig-number-at(it.element)],
        text(size: 9pt, fill: ink, it.body()),
        text(size: 9pt, fill: slate, it.page()),
      )))
    }
    v(g(1.25), weak: true)
    link(it.element.location(), grid(
      columns: (g(4), 1fr, auto),
      text(font: font-display, weight: 700, fill: accent, it.prefix()),
      text(weight: 600, fill: ink, it.body()),
      text(weight: 600, fill: ink, it.page()),
    ))
  }
  show outline.entry.where(level: 2): it => {
    link(it.element.location(), grid(
      columns: (g(4), g(4.5), 1fr, auto),
      [], text(fill: slate, size: 9.5pt, it.prefix()),
      text(size: 9.5pt, fill: ink, it.body()),
      text(size: 9.5pt, fill: slate, it.page()),
    ))
  }

  body
}
