// Generated data (docs/tools/generate.py) and direct content reads.
#import "brand.typ": *

#let stats        = json("/docs/generated/stats.json")
#let commands     = json("/docs/generated/commands.json")
#let config-rows  = json("/docs/generated/config.json")
#let versions     = json("/docs/generated/versions.json")
#let requirements = json("/docs/generated/requirements.json")
#let cited-requirements = json("/docs/generated/cited-requirements.json")
#let containers   = json("/docs/generated/containers.json")
#let k8s          = json("/docs/generated/k8s.json")
#let packages     = json("/docs/generated/packages.json")
#let endpoints    = json("/docs/generated/endpoints.json")
#let parser       = json("/docs/generated/parser.json")
#let db-schema    = json("/docs/generated/db-schema.json")
#let test-stats   = json("/docs/generated/tests.json")
#let ci-jobs      = json("/docs/generated/ci.json")
#let status-areas = json("/docs/generated/status.json")

// Content files are read directly from the repository.
#let content(name) = yaml("/Story/content-yaml/" + name + ".yaml")

#let req-by-id(id) = requirements.find(r => r.id == id)
#let reqs-in(prefix) = requirements.filter(r => r.id.starts-with(prefix))
