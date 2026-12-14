# Tourney: game tournaments REST API

Advanced Server Programming final project (Dongseo University, 2026 fall). Spring Boot 4.1, Java 21, MySQL 8.4, JWT.

Contents: [About](#about) · [Setup](#setup) · [Run](#run) · [API](#api) · [Rules](#rules) ·
[Authentication](#authentication) · [Errors](#errors) · [Client](#client) · [AI use](#ai-use)

## About

---
This API is for managing local game tournaments. Players enlist themselves. Organizer creates events.

### Data model

Three tables. An admin manages events; players create entries (sign-ups) under them, each owned by its player.

The URLs keep the proposal's word *entry*. In the code and the database an entry is a `Signup` (table `signup`),
so it is not mixed up with `Event`.

#### Table `app_user`

| Column          | Type         | Constraints                  |
|-----------------|--------------|------------------------------|
| `id`            | BIGINT       | Primary key, auto-generated  |
| `username`      | VARCHAR(20)  | NOT NULL, UNIQUE             |
| `password_hash` | VARCHAR(100) | NOT NULL (BCrypt)            |
| `role`          | VARCHAR(20)  | NOT NULL, `USER` or `ADMIN`  |

#### Table `event`

| Column       | Type         | Constraints                                          |
|--------------|--------------|------------------------------------------------------|
| `id`         | BIGINT       | Primary key, auto-generated                          |
| `name`       | VARCHAR(100) | NOT NULL                                             |
| `game`       | VARCHAR(50)  | NOT NULL                                             |
| `spots_left` | INT          | NOT NULL, CHECK `>= 0`                               |
| `team_a`     | VARCHAR(50)  | NULL; both teams set and different, or both NULL     |
| `team_b`     | VARCHAR(50)  | NULL                                                 |
| `start_time` | DATETIME     | NOT NULL, CHECK `start_time < end_time`              |
| `end_time`   | DATETIME     | NOT NULL                                             |

#### Table `signup`

| Column        | Type        | Constraints                                     |
|---------------|-------------|-------------------------------------------------|
| `id`          | BIGINT      | Primary key, auto-generated                     |
| `event_id`    | BIGINT      | NOT NULL, foreign key to `event(id)`            |
| `owner_id`    | BIGINT      | NOT NULL, foreign key to `app_user(id)`         |
| `created_at`  | DATETIME    | NOT NULL, set by the server                     |
| `association` | VARCHAR(50) | NULL; the team played for (rule B)              |

#### Relationships

| Parent table | Child table | Join column                          | Cardinality                           |
|--------------|-------------|--------------------------------------|---------------------------------------|
| `event`      | `signup`    | `signup.event_id` = `event.id`       | One event has many sign-ups (1 : N)   |
| `app_user`   | `signup`    | `signup.owner_id` = `app_user.id`    | One account owns many sign-ups (1 : N)|

Neither foreign key cascades: an event that still has sign-ups cannot be deleted (P5 answers 409).

## Setup

---
### Prerequisites

- [Java Development Kit 21](https://www.oracle.com/java/technologies/javase/jdk21-archive-downloads.html)
- [MySQL 8.4.11](https://dev.mysql.com/downloads/mysql/8.4.html)
- [Docker Desktop](https://www.docker.com/products/docker-desktop/), only for [Run](#run) OPTION 3 (then the JDK and MySQL are not needed)

Gradle itself is not needed: the project's wrapper (`gradlew`, `gradlew.bat`) downloads it on first use.

### 1. MySQL database and user

Before running the project, you must set up the database.

Log in to MySQL as root: open *MySQL 8.4 Command Line Client* from the Start menu (Windows), or run `mysql -u root -p`
(the `mysql` program is in `C:\Program Files\MySQL\MySQL Server 8.4\bin` on Windows, if it is not on your `PATH`).

Then run `setup.sql`. It holds the three steps below
(with `IF NOT EXISTS`, so running it twice is harmless):
```mysql
source /path/to/root/of/project/setup.sql;
```
Write the path with forward slashes, also on Windows (`source C:/Users/you/tourney/setup.sql;`): in the mysql shell a
backslash starts a command, so `C:\Users\...` fails with `Unknown command '\U'`. Spaces in the path are fine.

Or type them yourself, after having logged in as root:
1. Create the database:
```mysql
CREATE DATABASE tourneydb;
```
2. Create the user the app connects as (its password goes into `.env` in step 2):
```mysql
CREATE USER 'tourneyapp'@'localhost' IDENTIFIED BY 'tourneyapp1234';
```
3. Grant all privileges to this database for that user:
```mysql
GRANT ALL PRIVILEGES ON tourneydb.* TO 'tourneyapp'@'localhost';
FLUSH PRIVILEGES;
```
*NOTE: linux users might experience unexpected behavior when using `localhost` to loopback instead of 127.0.0.1*

### 2. `.env`: the secrets

The app reads its secrets from a `.env` file in the project root. It is git-ignored; `.env.example` shows every setting.

Copy it, from the project root:

#### Windows

```ps1
Copy-Item .env.example .env
```

#### Linux

```bash
cp .env.example .env
```

Then fill in the two required lines of `.env`:

```properties
DB_PASSWORD=tourneyapp1234
JWT_SECRET=<at least 32 characters>
```

`JWT_SECRET` signs the login tokens (HS256) and must be at least 32 characters. To make a random one:

#### Windows (PowerShell)

```ps1
$b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

#### Linux

```bash
openssl rand -base64 48
```

The other settings in `.env.example` (`DB_URL`, `DB_USER`, `CORS_ORIGINS`) are optional and stay commented out for this setup.

### 3. Tables and sample data: `reset.sql`

Logged in to MySQL (as root, or as `tourneyapp` with `mysql -u tourneyapp -p`), run `reset.sql`, again with forward slashes:
```mysql
use tourneydb;
source /path/to/root/of/project/reset.sql;
```

`reset.sql` drops and recreates the three tables, then inserts the sample data below. Run it again any time to go back to
exactly this data, for example before running `api.http`.

### Sample data

The ids are always the same, because the tables are dropped and recreated each time. The passwords are sample-only,
for trying the API in class.

| Account | Role    | Password    | Owns                    |
|---------|---------|-------------|-------------------------|
| `admin` | `ADMIN` | `admin1234` | nothing                 |
| `loop`  | `USER`  | `loop1234`  | sign-ups 1, 2, 3        |
| `back`  | `USER`  | `back1234`  | sign-ups 4, 5, 6        |
| `127`   | `USER`  | `1271234`   | nothing                 |

| Event | Name       | Game     | Teams              | Spots left | Shows                                        |
|-------|------------|----------|--------------------|------------|----------------------------------------------|
| 1     | Winter Cup | CS1.6    | `navi`, `vitality` | 8 of 10    | Rule B: `faze` gets 400; P5 on it gets 409   |
| 2     | Duel Night | Tekken 8 | none               | 0 of 2     | Rule A: the next sign-up gets 409            |
| 3     | Aim Arena  | CS1.6    | none               | 30 of 32   | Rule B: any association gets 400             |

Each event has one sign-up from `loop` and one from `back`. Rule C: `back` changing sign-up 1 (loop's) gets 403.
Rule D: `loop` creating an event gets 403. `GET /api/event?game=cs1.6` returns events 1 and 3.

## Run

---
**OPTION 1**: From the project root (tourney), in PowerShell or cmd:

#### Windows

```ps1
.\gradlew.bat bootRun
```

#### Linux

```bash
./gradlew bootRun
```

This downloads Gradle on first run, then starts server on port `8080`. `Ctrl+C`, enter, `y`, enter to stop

---
**OPTION 2**: Building standalone jar and running it:

Build the .jar:

#### Windows

```ps1
.\gradlew.bat bootJar
```

#### Linux

```bash
./gradlew bootJar
```

Run the .jar (from the project root, so it finds `.env`):

#### Windows

```ps1
java -jar build\libs\tourney-2.0.jar
```

#### Linux

```bash
java -jar build/libs/tourney-2.0.jar
```

*Note: the file name follows the version in `build.gradle`; check `build/libs` after building.*

---
**OPTION 3**: MySQL and the app together, with Docker Compose:

This needs only [Docker Desktop](https://www.docker.com/products/docker-desktop/) and the `.env` file from Setup step 2
(its `DB_PASSWORD` and `JWT_SECRET`). No local MySQL, JDK or Setup steps 1 and 3: the `db` container creates the database
and the user, and loads `reset.sql` the first time it starts. Port 8080 must be free (stop OPTION 1 or 2 first).

```ps1
docker compose up --build
```

The first build takes a minute or two. The app starts once MySQL has loaded the sample data; `Ctrl+C` stops both.
`docker compose up --build -d` runs them in the background instead, and `docker compose down` stops them.

Always start it with `docker compose`, from the project root. The `tourney-app` image alone (`docker run`, or the Run button
in Docker Desktop) has no database and none of the `.env` settings: it looks for MySQL on its own `localhost`, finds none, and stops
with `Communications link failure` and `Unable to determine Dialect without JDBC metadata`.

To go back to the sample data while it runs (like running `reset.sql`):

#### Windows (PowerShell)

```ps1
Get-Content reset.sql -Raw | docker compose exec -T db sh -c 'mysql -utourneyapp -p"$MYSQL_PASSWORD" tourneydb'
```

#### Linux

```bash
docker compose exec -T db sh -c 'mysql -utourneyapp -p"$MYSQL_PASSWORD" tourneydb' < reset.sql
```

(mysql warns that a password on the command line is insecure: harmless here, the password never leaves the container.)
Or start from nothing: `docker compose down -v` deletes the database volume, and the next `docker compose up` loads
`reset.sql` again. A plain `docker compose down` keeps the data.

The files: `Dockerfile` (a JDK stage builds the jar with the Gradle wrapper; the final image holds only a Java 21 runtime and
the jar, run as a non-root user), `docker-compose.yml` (`db` is `mysql:8.4` with a health check, `app` waits for it and gets
`DB_URL=jdbc:mysql://db:3306/tourneydb`), `.dockerignore` (keeps `.env` and `build/` out of the image).

---
Once it runs:

- the client: `http://localhost:8080/` (see [Client](#client))
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- every request in order: [`api.http`](api.http) (see [API](#api))

### Tests

The tests need neither MySQL nor `.env`. From the project root:

#### Windows

```ps1
.\gradlew.bat test
```

#### Linux

```bash
./gradlew test
```

All tests must pass. Report is stored at `build/reports/tests/test/index.html`.

| Class                         | Kind                         | What it checks                                                                                   |
|-------------------------------|------------------------------|--------------------------------------------------------------------------------------------------|
| `AuthApiTest`                 | API test (MockMvc)           | A1, A2 and tokens: 201, 409, 400, and 401 for no token, a bad token or HTTP Basic                |
| `EventApiTest`                | API test (MockMvc)           | P1–P5 and rule D: status code and `ApiError` message for 200, 201, 204, 400, 403, 404, 409       |
| `SignupApiTest`               | API test (MockMvc)           | C1–C6 with rules A (409), B (400) and C (403), and that spots are taken and given back correctly |
| `EventServiceTest`            | Unit test (Mockito)          | `EventService` alone: P5 with entries → 409 and nothing deleted, P4's team guard, P2's filter    |
| `SignupServiceTest`           | Unit test (Mockito)          | `SignupService` alone: rules A, B and C, the owner comes from the token, spots taken and freed   |
| `ServerHelloApplicationTests` | Native test                  | The application context starts                                                                   |

The seven required failures are marked `// R7 #1` to `// R7 #7` in the API tests: rule A → 409 (#1), rule B → 400 (#2),
rule C → 403 (#3), rule D → 403 (#4), no token → 401 (#5), P5 with entries → 409 (#6), validation → 400 (#7).

The API tests (through their shared `ApiTestBase`) and `ServerHelloApplicationTests` run with the `test` profile (`@ActiveProfiles("test")`), which reads
`src/test/resources/application-test.properties` on top of the normal settings.

It swaps in:

1. **An in-memory H2 database** (in MySQL mode) instead of MySQL. It's built from the project's own `reset.sql` at startup. Hibernate still validates the entities against those tables.
2. **A fixed JWT signing key** that's used in tests.

Each API test is `@Transactional` and rolled back, so every test starts from the `reset.sql` data.

The two service tests need none of this: they start no Spring and no database. Mockito fakes the repositories, so each test
decides what the "database" returns and checks what the service saved, changed or refused. `build.gradle` loads Mockito as a
Java agent for the test JVM, as Mockito's documentation asks.

Only the service tests: `.\gradlew.bat test --tests "*ServiceTest"`.

## API

---
All 13 endpoints work. A missing token gives 401 and a `USER` token on an admin endpoint gives 403.

| #  | Method | Path                     | Login           | Purpose                                      |
|----|--------|--------------------------|-----------------|----------------------------------------------|
| A1 | POST   | /api/auth/signup         | none            | Create a `USER` account                      |
| A2 | POST   | /api/auth/login          | none            | Get a JWT                                    |
| P1 | POST   | /api/event               | `ADMIN`         | Create an event                              |
| P2 | GET    | /api/event?game=         | none            | List events, optionally of one game          |
| P3 | GET    | /api/event/{id}          | none            | Get one event                                |
| P4 | PUT    | /api/event/{id}          | `ADMIN`         | Replace an event                             |
| P5 | DELETE | /api/event/{id}          | `ADMIN`         | Delete an event (409 while it has entries)   |
| C1 | POST   | /api/event/{id}/entry    | any             | Enter an event (rules A and B)               |
| C2 | GET    | /api/event/{id}/entry    | none            | List an event's entries                      |
| C3 | GET    | /api/entry/mine          | any             | List my entries                              |
| C4 | GET    | /api/entry/{id}          | owner or admin  | Get one entry                                |
| C5 | PUT    | /api/entry/{id}          | owner           | Change an entry's association (rule B)       |
| C6 | DELETE | /api/entry/{id}          | owner or admin  | Leave an event (gives the spot back)         |

- **A1** answers 201 with `id`, `username` and `role` (never the password). The username must be 3 to 20 lowercase letters or
  digits and the password 8 to 72 characters (400 otherwise); a taken username is 409 `username {name} is taken`.
- **A2** answers 200 with `accessToken`, `tokenType` (`Bearer`) and `expiresIn` (seconds); see [Authentication](#authentication).
- **P1** answers 201 with the new event and `Location: /api/event/{id}`. A broken body is a 400 `request has invalid fields`
  with one `fieldErrors` entry per problem; teams must be both set or both empty, and different. A blank team counts as no team.
- **P2** returns every event, soonest first. `?game=cs1.6` keeps one game and ignores case. No match is `200 []`;
  a blank filter or one over 50 characters is 400 `game filter must be 1 to 50 characters`.
- **P3** for an id that does not exist is 404 `event {id} not found`.
- **P4** replaces every field (same validation as P1) and answers 200. While an event has entries its teams cannot change,
  since each entry picked one of them: 409 `event {id} has entries, so its teams cannot change`.
- **P5** answers 204, or 409 `event {id} still has entries` while anyone is entered.
- **C1** answers 201 with the entry and `Location: /api/entry/{id}`, and takes one spot. The owner is always the logged-in
  account, never something in the body. The body `{ "association": "navi" }` is optional for an event without teams.
  Team names match regardless of case (`NAVI` is stored as `navi`). Rule B is checked before rule A.
  A player has at most one entry per event: a second C1 for the same event is 409 `you already have an entry in event {id}`,
  whichever team it names. To switch teams, change the existing entry with C5.
- **C2** lists an event's entries, oldest first (404 if the event does not exist). **C3** lists the caller's own entries (`[]` if none).
- **C4** answers 404 for a missing entry first, then 403 `entry {id} belongs to another user` unless the caller owns it or is `ADMIN`.
  Each entry comes back with its event's name and its owner's username, loaded in the same query.
- **C5** changes only `association`, and only the owner may (even `ADMIN` gets 403); rule B applies again. It cannot move an
  entry to another event, so it never takes a spot and rule A does not apply.
- **C6** (owner or `ADMIN`) answers 204 and gives the spot back to the event.

Requests and responses are Java records (`*Request`, `*Response`); no entity is ever sent or accepted directly.

### Who gets what

Every endpoint called with no token, as `loop` (`USER`) and as `admin`, on the sample data (checked against the running app):

| #  | Request                    | No token | `loop` | `admin` |
|----|----------------------------|----------|--------|---------|
| A1 | POST /api/auth/signup      | 201      | 201    | 201     |
| A2 | POST /api/auth/login       | 200      | 200    | 200     |
| P1 | POST /api/event            | 401      | 403    | 201     |
| P2 | GET /api/event?game=cs1.6  | 200      | 200    | 200     |
| P3 | GET /api/event/1           | 200      | 200    | 200     |
| P4 | PUT /api/event/3           | 401      | 403    | 200     |
| P5 | DELETE /api/event/{new}    | 401      | 403    | 204     |
| C1 | POST /api/event/{new}/entry | 401     | 201    | 201     |
| C2 | GET /api/event/1/entry     | 200      | 200    | 200     |
| C3 | GET /api/entry/mine        | 401      | 200    | 200     |
| C4 | GET /api/entry/1 (loop's)  | 401      | 200    | 200     |
| C5 | PUT /api/entry/1 (loop's)  | 401      | 200    | 403     |
| C6 | DELETE /api/entry/{own}    | 401      | 204    | 204     |

`back` on loop's entry gets 403 for C4, C5 and C6 (rule C). C1 uses an event made for the check: `loop` already has an entry
in every sample event, so C1 on those answers 409 (one entry per event).

### Swagger

`http://localhost:8080/swagger-ui.html` lists the 13 endpoints. To call the protected ones (marked with a padlock):
log in with A2, copy `accessToken`, press **Authorize** and paste it (without `Bearer `).

### api.http

[`api.http`](api.http) calls every endpoint in order (A1, A2, P1–P5, C1–C6): 61 requests, every success and every failure
listed above, each titled with the status and message it should get. Run `reset.sql` first, then the three logins at the top
(they keep `adminToken`, `loopToken` and `backToken`), then the rest top to bottom. It uses the IntelliJ HTTP Client format.

## Rules

---
| Rule | What                                                                                   | Status and message                                        | Checked in                                                         |
|------|----------------------------------------------------------------------------------------|-----------------------------------------------------------|--------------------------------------------------------------------|
| A    | An entry needs a free spot: `spotsLeft` must be above 0                                | 409 `no more spots left in the tournament`                | `SignupService.create` (C1)                                        |
| B    | An entry's `association` must be `teamA` or `teamB` of its event (case ignored); none for an event without teams | 400 `entry must match either team listed in the event` | `SignupService.requireMatchingTeam`, called by `create` (C1) and `update` (C5) |
| C    | Only the owner changes an entry (C5); the owner or `ADMIN` reads (C4) or deletes (C6) | 403 `entry {id} belongs to another user`                  | `SignupService.update` (C5), `SignupService.find` (C4, and C6 through `delete`) |
| D    | Only `ADMIN` creates, changes or deletes events (P1, P4, P5)                           | 403 `admin role required`                                 | `SecurityConfig.filterChain` (`hasRole("ADMIN")`)                  |
| P5   | An event that still has entries cannot be deleted                                     | 409 `event {id} still has entries`                        | `EventService.delete`                                              |
| P4   | While an event has entries, its teams cannot change                                    | 409 `event {id} has entries, so its teams cannot change`  | `EventService.update`                                              |
| C1   | One entry per player per event (whichever team; switching teams is C5)                 | 409 `you already have an entry in event {id}`             | `SignupService.create`, backed by `UNIQUE (event_id, owner_id)` in `reset.sql` |

`SecurityConfig` can only see the method, the URL and the role. Ownership (rule C) needs the sign-up row, so the service loads it first (404 if missing), then compares the owner (403 if it belongs to someone else).

Rule A is checked after the event row is locked (`EventRepository.findByIdForUpdate`, `SELECT ... FOR UPDATE`), so two
players cannot both take the last spot: the second waits, then sees 0 and gets 409. C6 gives the spot back in one SQL
statement (`spots_left = spots_left + 1`), so it cannot overwrite a spot taken at the same moment.

## Authentication

---
Accounts live in `app_user` table. Passwords are stored as BCrypt hashes. 2 roles for any account: `USER` or `ADMIN`. Signing up always gives `USER`, even if a request asks otherwise.

### Logging in

Logging in works only with a JWT Bearer token.

1. Call `POST /api/auth/login` once with `{ "username": "...", "password": "..." }`. The response will have `accessToken` valid for 30 minutes (`app.jwt.ttl-minutes`)
2. Send it as `Authorization: Bearer <accessToken>` on every later request that needs a login

The token is signed with HS256 using `JWT_SECRET` from `.env`. It carries the username (`sub`) and the role (`role`), which Spring turns into `ROLE_USER` or `ROLE_ADMIN`.

The sample accounts and their passwords are listed under [Sample data](#sample-data).

| Situation                                | Status | Message                       |
|------------------------------------------|--------|-------------------------------|
| No token on a request that needs one     | 401    | `login required`              |
| Token not signed by server, or expired   | 401    | `token is invalid or expired` |
| Wrong password on login                  | 401    | `wrong username or password`  |
| Valid token, but not `ADMIN`             | 403    | `admin role required`         |

A token that is sent is always checked, even on a public `GET`: a broken one gets 401 there too.

## Errors

---
Every failure answers with the same JSON body, `ApiError` (`error/ApiError.java`), written by `error/ApiExceptionHandler.java`:

| Field         | Meaning                                                              |
|---------------|----------------------------------------------------------------------|
| `status`      | the HTTP status code                                                 |
| `error`       | its standard name (`Bad Request`, `Conflict`, ...)                   |
| `message`     | what went wrong, in words                                            |
| `path`        | the URL that was called                                              |
| `fieldErrors` | for invalid bodies, one `{ field, message }` per problem; else `[]`  |

One real example per status, taken from the running app with the sample data:

**400**, invalid body (P1 with a blank name, negative spots and the end before the start):
```json
{"status":400,"error":"Bad Request","message":"request has invalid fields","path":"/api/event",
 "fieldErrors":[{"field":"timeRangeValid","message":"startTime must be before endTime"},
                {"field":"name","message":"name is required"},
                {"field":"spotsLeft","message":"spotsLeft must be 0 or more"}]}
```

**400**, rule B (`loop` enters Winter Cup for `faze`):
```json
{"status":400,"error":"Bad Request","message":"entry must match either team listed in the event","path":"/api/event/1/entry","fieldErrors":[]}
```

**401**, no token:
```json
{"status":401,"error":"Unauthorized","message":"login required","path":"/api/entry/mine","fieldErrors":[]}
```

**403**, rule D (`loop` creates an event):
```json
{"status":403,"error":"Forbidden","message":"admin role required","path":"/api/event","fieldErrors":[]}
```

**404**, an event that does not exist:
```json
{"status":404,"error":"Not Found","message":"event 99 not found","path":"/api/event/99","fieldErrors":[]}
```

**409**, rule A (`loop` enters the full Duel Night):
```json
{"status":409,"error":"Conflict","message":"no more spots left in the tournament","path":"/api/event/2/entry","fieldErrors":[]}
```

Other client mistakes are 400 too: a body that is missing or not valid JSON (`request body is missing or is not valid JSON`),
an id that is not a number (`'id' has wrong type`). A client mistake never answers 500; only an unexpected server fault does,
as `Unexpected server error` (the details go to the server log, not to the client).

## Client

---
`client/` is one HTML page with plain JavaScript (`index.html`, `app.js`, no libraries). It does the five things of R10:

1. **Log in** (A2). The token is kept in `sessionStorage` (until the tab closes) and sent as `Authorization: Bearer` on every call.
2. **Events** (P2), loaded when the page opens; an optional game filter.
3. **Enter an event** (C1): pick an event, type a team if it has teams.
4. **My entries** (C3).
5. **Refusals**: every failed call shows the status and the server's `ApiError` message (and each `fieldErrors` line) in the box at the top,
   for example `409 Conflict: no more spots left in the tournament` when entering Duel Night.

Beyond R10, section **5. Leave an event** (C6) lists the logged-in player's entries; Leave removes the chosen one and gives its
spot back. My entries and that list load by themselves after login.

**Opening it:** start the server (see [Run](#run)) and go to `http://localhost:8080/`. At build time Gradle copies `client/` into
the jar's `static/` folder (`processResources` in `build.gradle`), so the server itself serves the page, from `bootRun` and from
`java -jar` alike. Page and API share one origin, so the browser needs no CORS. Only `/`, `/index.html` and `/app.js` are public
(`SecurityConfig`); everything under `/api` keeps its own rules.

To open the page from somewhere else instead (another port, for example `python -m http.server 5500 --directory client`), start
the server with that origin allowed: `CORS_ORIGINS=http://localhost:5500`. The page then calls `http://localhost:8080`.

## AI use

---

Claude Opus 5.5 was used for Java questions and consulting, documentation, and for simple but repetitive coding work.
