# Textadventure

Text adventure project with a Java 21/Spring Boot backend scaffold, a React/TypeScript frontend scaffold, and story content. Gameplay, database integration, YAML import, and the game clock are not implemented yet.

- [AGENTS.md](AGENTS.md) describes the repository structure, implementation rules, current gaps, known content/specification differences, and first backend milestone.
- [Functional requirements](functional-requirements.md) define the intended product and its original priorities. Implementation policies, including the stricter AI state-change rule for `E14-01`, belong in AGENTS.md.
- [Backend setup and verification](Backend/README.md): from `Backend/`, run `.\mvnw.cmd spring-boot:run` to start or `.\mvnw.cmd -B verify` to test/build on Windows; use `./mvnw` on macOS/Linux.
- [Frontend setup](Frontend/README.md): from `Frontend/`, run `npm ci`, then `npm run dev`; verify with `npm run lint` and `npm run build`.
- [YAML content format](Story/content-yaml/README.md): authored examples live in `Story/content-yaml/` and are not currently loaded by the backend.

`Backend/docker-compose.yml` starts the backend/database scaffold with `docker compose up --build` from `Backend/`. The backend has no database integration yet. CI currently builds a combined frontend/backend release image using `Docker/Dockerfile`; the intended separate frontend/backend/database deployment remains future work (`E15`).

The YAML example currently represents 120 real minutes per game day, while the intended milestone default is 20 minutes (`E08-02`). AGENTS.md records this mismatch and the unresolved story/schedule scope differences (`E06-07`, `E18-02`–`E18-04`, `E18-07`). A documentation update does not implement or reprioritize those features.

## Documentation (PDF)

The technical documentation (game concept, target architecture, operations, ADRs) is written in German as docs-as-code under [`docs/`](docs/README.md) and built into a single PDF:

```bash
make docs-setup   # once: Python environment for the generators
make docs         # → docs/build/answer-key-dokumentation-v<version>.pdf
make docs-check   # spelling (LanguageTool), links, references, PDF checks
```

Ready-made PDFs: [example of the documentation](docs/examples/answer-key-dokumentation-v1.0.0.pdf) and the hand-made [project overview](docs/projektvorstellung/answer-key-projektvorstellung-v1.0.0.pdf).

Requires Typst 0.15.1, D2 0.9.0, Python 3.12+ and poppler (see [`docs/README.md`](docs/README.md)). The CI workflow (`.github/workflows/docs.yml`) never runs automatically; start it by hand from the Actions tab. See [`docs/README.md`](docs/README.md#was-automatisch-passiert-und-was-nicht) for what runs when.
