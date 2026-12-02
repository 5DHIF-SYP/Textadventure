// Answer Key – Technische Dokumentation
// Build: make docs   (see docs/README.md)
#import "template/brand.typ": *
#import "template/layout.typ": *
#import "template/components.typ": *
#import "template/cover.typ": cover

#show: doc
#status-rows.update(true)

#cover()

// ------------------------------------------------------------ front matter
#include "chapters/front.typ"

#outline(title: [Inhalt], depth: 2)

// ------------------------------------------------------------ main part
#set heading(numbering: chapter-numbering)
#include "chapters/00-summary.typ"
#include "chapters/01-introduction.typ"
#include "chapters/02-game-design.typ"
#include "chapters/03-architecture.typ"
#include "chapters/04-engine.typ"
#include "chapters/05-data-model.typ"
#include "chapters/06-infrastructure.typ"
#include "chapters/07-quality.typ"
#include "chapters/08-decisions.typ"
#include "chapters/09-roadmap.typ"

// ------------------------------------------------------------ appendix
#set heading(numbering: appendix-numbering)
#counter(heading).update(0)
#include "chapters/appendix.typ"
