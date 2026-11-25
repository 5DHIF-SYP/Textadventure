// Generated data (docs/tools/generate.py) and direct content reads.
#import "brand.typ": *

#let stats        = json("/docs/generated/stats.json")
#let commands     = json("/docs/generated/commands.json")
#let config-rows  = json("/docs/generated/config.json")
#let versions     = json("/docs/generated/versions.json")
#let requirements = json("/docs/generated/requirements.json")

// Content files are read directly from the repository.
#let content(name) = yaml("/Story/content-yaml/" + name + ".yaml")

// Show measured repository figures (tests, lines of code) only on request:
//   typst compile --input measured=true …
#let show-measured = sys.inputs.at("measured", default: "false") == "true"

#let req-by-id(id) = requirements.find(r => r.id == id)
#let reqs-in(prefix) = requirements.filter(r => r.id.starts-with(prefix))

// Number formatting with a narrow no-break space as thousands separator.
#let fmt(n) = {
  let s = str(n)
  if s.len() <= 3 { return s }
  let out = ""
  for (i, c) in s.clusters().rev().enumerate() {
    if i > 0 and calc.rem(i, 3) == 0 { out = " " + out }
    out = c + out
  }
  out
}
