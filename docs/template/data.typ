// Generated data (docs/tools/generate.py) and direct content reads.
#import "brand.typ": *

#let stats        = json("/docs/generated/stats.json")
#let commands     = json("/docs/generated/commands.json")
#let config-rows  = json("/docs/generated/config.json")
#let versions     = json("/docs/generated/versions.json")
#let requirements = json("/docs/generated/requirements.json")

// Content files are read directly from the repository.
#let content(name) = yaml("/Story/content-yaml/" + name + ".yaml")

#let req-by-id(id) = requirements.find(r => r.id == id)
#let reqs-in(prefix) = requirements.filter(r => r.id.starts-with(prefix))
