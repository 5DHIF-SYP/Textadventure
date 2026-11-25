# Documentation build (see docs/README.md)
.PHONY: docs docs-amber docs-check docs-preview docs-clean docs-setup

docs-setup:
	python3 -m venv docs/tools/.venv
	docs/tools/.venv/bin/pip install -q -r docs/tools/requirements.txt

docs:
	docs/tools/build.sh

docs-amber:
	ACCENT=amber docs/tools/build.sh

docs-check: docs
	docs/tools/check.sh

docs-preview: docs
	docs/tools/preview.sh

docs-clean:
	rm -rf docs/build docs/generated
