# Textadventure

Text adventure project with a Java 21/Spring Boot backend, PostgreSQL/JDBC and Flyway infrastructure, a React/TypeScript frontend scaffold, and story content. Gameplay, persistent game state, YAML import, and the game clock are not implemented yet.

The backend now provides read-only API help at `GET /api/help`, alongside the existing `/api/hello` connection check. This small step introduces a controller, response DTO, and application service, with English help loaded from a text resource. It is groundwork for `E13-11`, not an implemented in-game help command; see [backend API examples and tests](Backend/README.md#api-hilfe).

`POST /api/commands` accepts `{"text":"go north"}` and forwards validated text to `application/GameCommandService`, the future game-engine integration point. The engine is not connected: valid submissions return `501` with an English message; invalid text/JSON returns `400`. No gameplay parsing or state changes are performed through this endpoint yet. See [the command API contract and frontend example](Backend/README.md#befehle-entgegennehmen) (`E01-01` partial, `NFR-06`, `NFR-10`).

The backend also has a deterministic command parser for `look` and directional movement phrases, plus pure tile movement rules that validate exits, walkability, blocking, and collisions. These rules do not update player state and are not yet connected to the command API or YAML importer. AI interpretation and persistent movement are not implemented. See the [parser](Backend/README.md#command-parser-erster-game-logic-schritt) and [movement rules](Backend/README.md#tile-bewegungsregeln) (`E01-02`, `E01-03`, `E02-01`–`E02-04`, `NFR-06`).

`domain/TileLookRules` now builds a read-only tile view with the directly connected tiles in each cardinal direction. It provides the foundation for `look` (`E04-04` partial, `E13-05` partial); room details, objects, NPCs, runtime player state, and API wiring remain future work. See [tile look behavior](Backend/README.md#tile-ansicht-look).

The game engine and its planned HTTP contract are described in [Backend/API.md](Backend/API.md). An AI interpreter for text the parser does not understand is prepared (`ai` package, with a client for the school AI that is only active when `AI_API_KEY` is set) but not connected yet: there is no wiring in `GameCommandService` (`E01` partial, `E14-01`, `E14-03`).

- [AGENTS.md](AGENTS.md) describes the repository structure, implementation rules, current gaps, known content/specification differences, and first backend milestone.
- [Functional requirements](functional-requirements.md) define the intended product and its original priorities. Implementation policies, including the stricter AI state-change rule for `E14-01`, belong in AGENTS.md.
- [Backend setup and verification](Backend/README.md): configure the PostgreSQL connection, then run `.\mvnw.cmd spring-boot:run` from `Backend/` to start or `.\mvnw.cmd -B verify` to test/build on Windows; use `./mvnw` on macOS/Linux. Verification requires a running Docker engine for isolated PostgreSQL integration tests.
- [Frontend setup](Frontend/README.md): from `Frontend/`, run `npm ci`, then `npm run dev`; verify with `npm run lint` and `npm run build`.
- [YAML content format](Story/content-yaml/README.md): authored examples live in `Story/content-yaml/` and are not currently loaded by the backend.

To start with Compose, copy `Backend/.env.example` to `Backend/.env`, set `POSTGRES_PASSWORD` (matching existing credentials when reusing a database volume), then run `docker compose up --build` from `Backend/`. The backend now requires PostgreSQL; local Maven/IDE/JAR launches need `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` in their environment. Compose `.env` values are not automatically loaded by Maven. Database data remains in the existing named volume; no data reset is performed.

Flyway runs at startup with validation enabled and cleanup disabled. No gameplay schema or production SQL migration is introduced until the data model is agreed with the DB/game-logic team. Tests use a separate test-only migration to check startup, invalid credentials, and preservation of rows/migration history after application restart (`E11-03` / `E12-01` foundation, `E12-04`, `E15-03`). Database health is included in readiness. See [database and migration policy](Backend/README.md#datenbank-und-migrationen).

CI currently builds a combined frontend/backend release image using `Docker/Dockerfile`; the intended separate frontend/backend/database deployment remains future work (`E15`).

The YAML example currently represents 120 real minutes per game day, while the intended milestone default is 20 minutes (`E08-02`). AGENTS.md records this mismatch and the unresolved story/schedule scope differences (`E06-07`, `E18-02`–`E18-04`, `E18-07`). These features remain unimplemented and their priorities are unchanged.
