# Textadventure

Text adventure project with a Java 21/Spring Boot backend scaffold, a React/TypeScript frontend scaffold, and story content. Gameplay, database integration, YAML import, and the game clock are not implemented yet.

- [AGENTS.md](AGENTS.md) describes the repository structure, implementation rules, current gaps, known content/specification differences, and first backend milestone.
- [Functional requirements](functional-requirements.md) define the intended product and its original priorities. Implementation policies, including the stricter AI state-change rule for `E14-01`, belong in AGENTS.md.
- [Backend setup and verification](Backend/README.md): from `Backend/`, run `.\mvnw.cmd spring-boot:run` to start or `.\mvnw.cmd -B verify` to test/build on Windows; use `./mvnw` on macOS/Linux.
- From `Frontend/`, run `npm ci` and `npm run dev`. Open `http://localhost:5173/?mock=1` for the local console demo. Run `npm test`, `npm run lint` and `npm run build` to verify. The console targets `POST /api/commands`. Live gameplay requires the server's command execution and game view. [Frontend setup](Frontend/README.md)
- [YAML content format](Story/content-yaml/README.md): authored examples live in `Story/content-yaml/` and are not currently loaded by the backend.

The local demo remains playable when the browser blocks session storage and allows another startup attempt after a failure. See [frontend startup](Frontend/README.md#starten) for verification.

Type `help` to learn how to enter commands, look around, and move. If the game view fails to load, open `Game help` beside the retry button. [Frontend help](Frontend/README.md#hilfe-im-spiel)

The console shows a [processing status](Frontend/README.md#befehlsverarbeitung) while a command is in flight. The client uses [request deadlines](Frontend/README.md#befehls-api) so a stalled response does not hold the console indefinitely. The [history controls](Frontend/README.md#konsolenverlauf) let you read older entries or jump to the latest output.

Press Up or Down in the command field to recall commands. Press Esc while browsing commands to return directly to your draft. [Console history](Frontend/README.md#konsolenverlauf)

The input preserves drafts above the command length limit and shows how to correct them. [Command API](Frontend/README.md#befehls-api)

`Backend/docker-compose.yml` starts the backend/database scaffold with `docker compose up --build` from `Backend/`. The backend has no database integration yet. CI currently builds a combined frontend/backend release image using `Docker/Dockerfile`; the intended separate frontend/backend/database deployment remains future work (`E15`).

The YAML example currently represents 120 real minutes per game day, while the intended milestone default is 20 minutes (`E08-02`). AGENTS.md records this mismatch and the unresolved story/schedule scope differences (`E06-07`, `E18-02`–`E18-04`, `E18-07`). A documentation update does not implement or reprioritize those features.

The first release uses English text (`E13-02`). See the [frontend text resources and preview instructions](Frontend/README.md#englische-texte-e13-02).

Person 3's inventory, quest and time display is integrated into the shared console
(`E05-02`, `E05-04`, `E05-09`, `E08-06`, `E09-06`, `E13-06`). Verify with
`npm run test:person3`, `npm test`, `npm run lint` and `npm run build` from Frontend/.
See [frontend integration contracts](Frontend/README.md#person-3-integration).