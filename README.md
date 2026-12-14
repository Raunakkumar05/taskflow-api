# TaskFlow

[![ci](https://github.com/Raunakkumar05/taskflow-api/actions/workflows/ci.yml/badge.svg)](https://github.com/Raunakkumar05/taskflow-api/actions/workflows/ci.yml)

A project and task management REST API built with Spring Boot, plus a browser
client served by the same application.

Teams create projects, add members, and move tasks through a fixed status flow.
The service handles JWT authentication, per-project permissions, filtered and
paginated queries, and a single JSON error contract. A small Kanban client ships
with it so the API can be used without maintaining a separate frontend project.

```
Java 21 · Spring Boot 3.5 · Spring Security 6 · JPA/Hibernate · MySQL 8 / H2 · JUnit 5 · Docker
```

---

## Contents

- [Architecture](#architecture)
- [Domain](#domain)
- [Running locally](#running-locally)
- [Configuration](#configuration)
- [API](#api)
- [Web client](#web-client)
- [Tests](#tests)
- [Build pipeline](#build-pipeline)
- [Project layout](#project-layout)
- [Implementation notes](#implementation-notes)
- [Deployment notes](#deployment-notes)
- [Roadmap](#roadmap)

---

## Architecture

One Spring Boot process serves both the API and the browser client. A request
passes through six layers, and there are two distinct exits for failures
depending on whether the rejection happens before or after the controller.

```mermaid
flowchart TD
    Browser["Browser<br/>index.html · app.js"]

    subgraph pipeline["Request pipeline"]
        Filter["JwtAuthenticationFilter<br/>verify token, load user"]
        Rules["SecurityConfig<br/>access rules"]
        Controller["Controller<br/>@Valid, DTO in"]
        Service["Service<br/>+ ProjectAccess"]
        Repo["Repository"]
        ORM["Hibernate"]
    end

    DB[("H2 dev · MySQL")]

    Browser -->|"Bearer token"| Filter
    Filter --> Rules
    Rules -->|"allowed"| Controller
    Controller --> Service
    Service --> Repo
    Repo --> ORM
    ORM -->|"SQL"| DB

    subgraph failures["Error exits"]
        Advice["GlobalExceptionHandler<br/>400 · 404 · 405 · 409 · 500"]
        SecErr["RestSecurityErrorHandler<br/>401 · 403"]
    end

    Controller -.->|"throws"| Advice
    Rules -.->|"rejects"| SecErr
```

The response travels back the same path: Hibernate materialises entities, the
service maps them to DTOs, and the controller serialises JSON. Nothing outside
the service layer ever sees an entity.

The split at the bottom is deliberate: anything thrown inside a controller is
handled by `@RestControllerAdvice`, but a filter rejection never reaches Spring
MVC, so `RestSecurityErrorHandler` writes that same JSON shape by hand. Without
it, 401 and 403 would come back as Spring's default HTML error page.

The persistence layer is one interface, `TaskRepository` / `ProjectRepository`,
backed by Hibernate. Nothing above it knows whether the schema is H2 or MySQL —
the `dev` and `mysql` profiles only change the datasource.

---

## Domain

Three entities and one join table:

| Entity | Notes |
|---|---|
| `User` | Email, BCrypt hash, `USER` / `ADMIN` role. Implements `UserDetails`. |
| `Project` | Name, description, owner, member set. Deleting a project cascades to its tasks. |
| `Task` | Title, description, `status`, `priority`, optional `dueDate`, assignee. Belongs to exactly one project. |
| `project_members` | Join table between projects and users. |

A task's status follows `TODO → IN_PROGRESS → IN_REVIEW → DONE`. Priority is one
of `LOW`, `MEDIUM`, `HIGH`, `URGENT`. `overdue` is not stored — it is derived at
serialisation time from `dueDate` and the current status.

**Access rules**

- Only the project owner or an `ADMIN` can update or delete a project, or change its members.
- Any member can read a project, create tasks in it, and move those tasks.
- A task can only be assigned to the project owner or one of its members.
- Admin-only routes live under `/api/admin`.

---

## Running locally

Requires **JDK 17+** (built and tested on JDK 23, targeting 21). Maven is not
needed — the wrapper is committed.

```bash
# Windows
.\mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

The default `dev` profile starts an in-memory H2 database and loads a small seed
data set, so nothing has to be installed.

| | |
|---|---|
| Web client | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Health | http://localhost:8080/actuator/health |
| H2 console | http://localhost:8080/h2-console |

The H2 console needs `jdbc:h2:mem:taskflow`, user `sa`, empty password.

**Seed accounts** (dev only — created by `DataInitializer`, disabled in tests):

| Role | Email | Password |
|---|---|---|
| `ADMIN` | `admin@taskflow.dev` | `Admin@123` |
| `USER` | `demo@taskflow.dev` | `Demo@123` |
| `USER` | `priya@taskflow.dev` | `Priya@123` |

Turn seeding off with `app.seed.enabled=false`.

---

## Configuration

Everything is environment-driven; the defaults target a local machine.

| Variable | Default | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev` (H2) or `mysql` |
| `DB_HOST` | `localhost` | MySQL host |
| `DB_PORT` | `3306` | MySQL port |
| `DB_NAME` | `taskflow` | Schema name, created if missing |
| `DB_USER` | `root` | MySQL user |
| `DB_PASSWORD` | *(empty)* | MySQL password |
| `JWT_SECRET` | dev value | HMAC key, minimum 32 characters |
| `JWT_EXPIRATION_MS` | `86400000` | Token lifetime (24 h) |

To run against MySQL:

```powershell
$env:SPRING_PROFILES_ACTIVE = "mysql"
$env:DB_PASSWORD = "<your-password>"
.\mvnw.cmd spring-boot:run
```

```bash
SPRING_PROFILES_ACTIVE=mysql DB_PASSWORD=<your-password> ./mvnw spring-boot:run
```

`database/setup.sql` creates the schema by hand if you prefer not to rely on
`createDatabaseIfNotExist`.

---

## API

Every route except register and login requires `Authorization: Bearer <token>`.
All responses are JSON.

### Authentication

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/auth/register` | Create an account, returns a token |
| `POST` | `/api/auth/login` | Authenticate, returns a token |
| `GET` | `/api/auth/me` | Current user |

### Projects

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/projects` | Create; caller becomes owner |
| `GET` | `/api/projects` | List owned + joined projects (`search`, `page`, `size`, `sort`) |
| `GET` | `/api/projects/{id}` | One project |
| `PUT` | `/api/projects/{id}` | Update (owner/admin) |
| `DELETE` | `/api/projects/{id}` | Delete with its tasks (owner/admin) |
| `GET` | `/api/projects/{id}/members` | List members |
| `POST` | `/api/projects/{id}/members/{userId}` | Add member (owner/admin) |
| `DELETE` | `/api/projects/{id}/members/{userId}` | Remove member (owner/admin) |

### Tasks

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/projects/{id}/tasks` | Create task in a project |
| `GET` | `/api/projects/{id}/tasks` | Filter by `status`, `priority`, `assigneeId`, `search`; paginated |
| `GET` | `/api/projects/{id}/tasks/stats` | Counts per status plus overdue |
| `GET` | `/api/tasks/{id}` | One task |
| `PUT` | `/api/tasks/{id}` | Full update |
| `PATCH` | `/api/tasks/{id}` | Partial update (status changes, reassignment) |
| `DELETE` | `/api/tasks/{id}` | Delete |
| `GET` | `/api/tasks/mine` | Tasks assigned to the caller, across all projects |

### Admin

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/admin/users` | Paginated user list |
| `PATCH` | `/api/admin/users/{id}/role` | Change a user's role |

### Errors

One shape for every failure:

```json
{
  "timestamp": "2026-01-14T09:12:31.442Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Unknown sort field 'doesNotExist'. Allowed fields: createdAt, updatedAt, name",
  "path": "/api/projects",
  "fieldErrors": null
}
```

| Status | Used for |
|---|---|
| `400` | Validation failure, malformed JSON, unknown sort field, oversized page |
| `401` | Missing, malformed or expired token |
| `403` | Authenticated but not allowed (not owner, not a member, not admin) |
| `404` | Unknown resource or unknown route |
| `405` | Wrong HTTP method for an existing route |
| `409` | Duplicate email, already a member |
| `500` | Unhandled — logged with the request path, generic body returned |

---

## Web client

`src/main/resources/static` contains a Kanban board that consumes the API. It is
plain HTML, CSS and JavaScript — no npm, no bundler, no second server. Spring
Boot serves it from the classpath and every call goes to the same `/api`
endpoints a third-party client would use.

Features: project sidebar with search, drag-and-drop between columns, priority
and status filters, title search, live per-project counters, a completion meter,
and a light/dark theme remembered in `localStorage`. Keyboard: `/` focuses
search, `n` opens the task form, `t` switches theme, `Esc` closes dialogs.

Static assets are permitted in `SecurityConfig`; the API behind them is not.

---

## Tests

```bash
./mvnw test
```

22 tests, all running against an isolated H2 database with seed data disabled.

| Class | Type | Covers |
|---|---|---|
| `JwtServiceTest` | Unit | Token creation, tampered signature, wrong key, expiry, short secret |
| `AuthFlowIntegrationTest` | MockMvc | Register, duplicate email, weak password, login, `/me`, missing token |
| `TaskLifecycleIntegrationTest` | MockMvc | Project → member → task → status change → filter → stats, 401/403 paths |
| `ApiBehaviourIntegrationTest` | MockMvc | 404/405/400 contract: unknown route, bad sort, oversized page, malformed JSON |

Integration tests go through the filter chain and JSON serialisation, not just
the service layer, so security regressions fail the build.

---

## Build pipeline

`.github/workflows/ci.yml` runs on every push and pull request to `main`:

```mermaid
flowchart LR
    Push["push / pull request<br/>to main"] --> Checkout

    subgraph ci["GitHub Actions · ubuntu-latest"]
        Checkout["actions/checkout@v4"] --> JDK["actions/setup-java@v4<br/>Temurin 21 + Maven cache"]
        JDK --> Verify["./mvnw -B verify"]
        Verify --> Tests["22 tests<br/>isolated H2, seeding disabled"]
        Tests --> Upload["actions/upload-artifact@v4<br/>surefire-reports"]
    end

    Upload --> Gate{{"green → mergeable"}}
```

The build runs on JDK 21 even though development happens on a newer JDK, because
`pom.xml` targets release 21 — that is the shortest way to catch an accidental
dependency on a newer API.

`verify` rather than `test`, so a broken jar or a bad packaging step fails the
run too. The container image is **not** built in CI; `docker compose up --build`
stays a local step.

---

## Project layout

```
taskflow-api/
├── pom.xml
├── mvnw, mvnw.cmd, .mvn/wrapper/       Maven wrapper
├── Dockerfile                          multi-stage build
├── docker-compose.yml                  API + MySQL
├── database/setup.sql
├── docs/api-examples.http              runnable request collection
├── .github/workflows/ci.yml            build + tests on push and PR
└── src
    ├── main/java/com/taskflow
    │   ├── TaskFlowApplication.java
    │   ├── admin/       AdminController
    │   ├── auth/        AuthController, AuthService, dto/
    │   ├── common/      PageResponse, Paging, exception/
    │   ├── config/      SecurityConfig, OpenApiConfig, DataInitializer
    │   ├── project/     Project, ProjectRepository, ProjectAccess, ProjectService, ProjectController
    │   ├── security/    JwtService, JwtAuthenticationFilter, CustomUserDetailsService, RestSecurityErrorHandler
    │   ├── task/        Task, TaskRepository, TaskSpecifications, TaskService, TaskController
    │   └── user/        User, Role, UserRepository
    ├── main/resources
    │   ├── application.properties
    │   ├── application-dev.properties
    │   ├── application-mysql.properties
    │   └── static/      index.html, css/, js/
    └── test/java/com/taskflow
```

---

## Implementation notes

Points where the obvious approach was not taken, and why.

**1. Project ownership is checked in the service layer, not in `SecurityConfig`.**
Spring Security can answer "is this caller authenticated" and "is this caller an
admin", but not "is this caller the owner of project 7". That is a business rule
over database state, so it lives in `ProjectAccess` and every mutating service
method calls it. It also makes the rule unit-testable without HTTP.

**2. Pagination parameters are validated against a whitelist.**
`sort=doesNotExist` is accepted by Spring Data and then fails inside Hibernate
with `UnknownPathException`, which surfaces as a 500. `Paging.validate` rejects
the request with a 400 that names the allowed fields, and also caps `size` at
100. The same guard stops callers sorting by lazy associations.

**3. Entities never leave the service layer.**
Controllers return DTOs and `spring.jpa.open-in-view=false` is set. Without
that, a lazy association touched during serialisation throws
`LazyInitializationException`; returning entities would also expose the password
hash and tie the JSON contract to the schema.

**4. The error contract is produced in two places, deliberately.**
`@RestControllerAdvice` covers anything thrown inside a controller. Exceptions
raised in a security filter never reach it, so `RestSecurityErrorHandler`
writes the same JSON body for 401 and 403 responses. Without that, the client
would receive Spring's default HTML error page for exactly the cases that matter
most.

**5. Filtering is expressed as Specifications.**
Four optional filters give 16 combinations. `TaskSpecifications` composes
predicates at runtime, so there is no query method per combination and no
string-concatenated JPQL.

**6. The JSON error body includes the request path.**
Added after a bad-sort request returned 500 with no indication of which endpoint
failed; `GlobalExceptionHandler` now logs method and path with the stack trace
and echoes the path in the response.

**7. The web client has no build step on purpose.**
It is a reference client, not the product. Keeping it dependency-free means the
repository stays a Java project and `git clone && ./mvnw spring-boot:run` is the
entire setup. It is also why the UI is a thin layer over the API rather than
something that hides the request/response design.

---

## Deployment notes

- `docker compose up --build` starts MySQL on `3307` and the API on `8080`.
- `ddl-auto` is `create-drop` for `dev`, `update` for `mysql`, and never `update`
  in a real environment. Move to Flyway + `validate` before production.
- `JWT_SECRET` must be supplied by the environment. The committed default exists
  only so the dev profile starts.
- Actuator exposes `health` and `info` only.

---

## Roadmap

- [ ] Refresh tokens and server-side logout (Redis-backed denylist)
- [ ] Flyway migrations, Testcontainers for the integration tests
- [ ] Comments and an activity log per task
- [ ] Touch-friendly dragging (HTML5 drag events do not fire on mobile)
- [ ] Rate limiting on `/api/auth/login`

---

## License

MIT — see [LICENSE](LICENSE).
