# Documentation website (see docs/README.md). Needs Node.js 22, Python 3 and D2.
.PHONY: docs docs-setup docs-dev docs-preview docs-image docs-clean

PYTHON := $(CURDIR)/docs/tools/.venv/bin/python

docs-setup:
	python3 -m venv docs/tools/.venv
	docs/tools/.venv/bin/pip install -q -r docs/tools/requirements.txt
	cd docs && npm ci

# Builds the website into docs/dist and checks every internal link
docs:
	cd docs && PYTHON=$(PYTHON) npm run build

# Development server with live reload on http://localhost:4321
docs-dev:
	cd docs && PYTHON=$(PYTHON) npm run dev

# Serves the built website from docs/dist
docs-preview: docs
	cd docs && npm run preview

# Same image as in CI, served on http://localhost:8368
docs-image:
	docker build -f Docker/docs.Dockerfile -t textadventure-docs .
	docker run --rm -p 8368:80 textadventure-docs

docs-clean:
	rm -rf docs/dist docs/generated docs/public/diagrams docs/.astro
