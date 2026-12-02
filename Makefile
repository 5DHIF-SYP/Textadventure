# Documentation build (see docs/README.md)
.PHONY: docs docs-check docs-preview docs-clean docs-setup docs-example overview

docs-setup:
	python3 -m venv docs/tools/.venv
	docs/tools/.venv/bin/pip install -q -r docs/tools/requirements.txt

docs:
	docs/tools/build.sh

docs-check: docs
	docs/tools/check.sh

docs-preview: docs
	docs/tools/preview.sh

# Example PDF in the repository; updated by hand, then committed
docs-example: docs
	cp docs/build/answer-key-dokumentation.pdf docs/examples/answer-key-dokumentation.pdf

docs-clean:
	rm -rf docs/build docs/generated

# Project overview; not part of the CI workflow
overview:
	docs/tools/overview.sh
