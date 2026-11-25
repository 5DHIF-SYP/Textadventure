// Title page and document information page.
#import "brand.typ": *
#import "layout.typ": meta
#import "components.typ": label-text

#let signet(size: 28pt) = box(
  width: size, height: size, radius: size * 0.22, fill: term-bg,
  align(center + horizon, text(font: font-mono, weight: 700, size: size * 0.42, fill: accent-on-dark)[>\_]),
)

#let cover(subtitle: project.subtitle, scope: project.scope, team: true) = page(margin: 0pt, header: none, footer: none)[
  // left accent band
  #place(left + top, rect(width: 7mm, height: 100%, fill: accent-fill))
  #pad(left: 7mm + margin, right: margin, top: margin + 4mm, bottom: margin)[
    #grid(
      columns: (auto, 1fr, auto), column-gutter: 10pt, align: horizon,
      signet(),
      text(font: font-display, weight: 700, size: 11pt, project.name),
      label-text[#subtitle],
    )

    #v(1fr)

    #text(font: font-display, weight: 800, size: 72pt, tracking: -0.035em, fill: ink)[
      #set par(leading: 0.12em)
      Answer\ Key
    ]
    #v(g(1))
    #text(font: font-display, size: 20pt, weight: 500, fill: ink, subtitle)
    #linebreak()
    #text(font: font-display, size: 20pt, weight: 500, fill: accent, scope)

    #v(g(5))

    // hero: real room output from the project overview
    #block(width: 82%, fill: term-bg, radius: 6pt, inset: (x: g(3), y: g(2.5)))[
      #set text(font: font-mono, size: 10pt, fill: term-fg)
      #set par(leading: 0.6em, spacing: 0.6em)
      #text(fill: accent-on-dark, weight: 700)[>] #text(fill: accent-on-dark)[look]
      #v(4pt)
      You are standing in front of the classroom.\
      North: A locked door.\
      East: A hallway.\
      You can see: Blackboard, Desk, Chair, Teacher
      #v(4pt)
      #text(fill: accent-on-dark, weight: 700)[>] #box(width: 6pt, height: 11pt, fill: accent-on-dark, baseline: 2pt)
    ]

    #v(1fr)

    #line(length: 100%, stroke: 0.5pt + hairline)
    #v(g(1.5))
    #set text(size: 8.5pt, hyphenate: false)
    #grid(
      columns: (1fr, 1fr, 1fr, 2fr), column-gutter: g(2), row-gutter: 5pt,
      label-text[Version], label-text[Stand], label-text[Commit], label-text[Herausgeber],
      text(weight: 600)[v#meta.version], meta.date, text(font: font-mono, meta.commit),
      project.authors.join(", "),
    )
    #if team {
      v(g(2))
      grid(
        columns: (2fr, 1fr, 2fr), column-gutter: g(2), row-gutter: 5pt,
        label-text[Projektleitung], [], label-text[Teams],
        project.leads.join(" · "), [], project.teams.join(" · "),
      )
    }
  ]
]
