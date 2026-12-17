# Architecture and contracts

## Service ownership

Each Maven module has its own executable artifact, Dockerfile, migrations, database credential and layered controller/service/repository/entity/DTO/mapper/config packages. The root is an aggregator; modules have no Java dependencies on each other. Mapping is manual, with records for DTOs.

| Service | Own database / user | Responsibility |
| --- | --- | --- |
| auth-service | retailflow_auth | BCrypt credentials, RS256 token issuance, employee lookup |
| task-service-1, task-service-2 | retailflow_task | Shared task state, optimistic locking, Auth REST client, producer and CSV client |
| notification-service | retailflow_notification | Idempotent Rabbit consumer, own-user inbox, STOMP delivery |
| activity-service | retailflow_activity | Idempotent Kafka consumer, manager-only event history |

One PostgreSQL 17 server hosts four separately owned logical databases. These are not four schemas in one database: each database contains its own `public` schema and Flyway history. Initialization creates non-superuser owners and revokes PUBLIC connection/schema privileges. Services receive only their own credentials. There are no cross-service database links or foreign keys; Task validates employees through authenticated Auth REST. Flyway coordinates concurrent Task replica startup. Hibernate uses `ddl-auto=validate`; stable seeds are installed once.

## HTTP conventions and authentication

All requests below go through `http://localhost:8080`; all except login require `Authorization: Bearer <JWT>`. JSON timestamps are ISO-8601 UTC; UUID identifiers are strings. `assignedTo`, `dueDate`, `completedAt`, and `readAt` can be null. JSON errors have `{ "status": 409, "message": "Task changed; reload before retrying" }`. Unknown/inaccessible owned records use 404. Authentication failures use 401; role failures 403; validation 400; invalid transitions/stale versions 409. Internal unexpected errors use a generic 500 response without stack traces.

Auth loads a password-protected PKCS12 RSA private keystore (alias `retailflow`) only in its container and signs RS256. The keystore password comes from local `.env` and is passed only to Auth; setup retains no plaintext private PEM. The public X509 PEM is mounted in all four services. Validation explicitly selects RS256, verifies issuer `retailflow-auth`, audience `retailflow`, expiration with zero clock skew, subject, username and MANAGER/EMPLOYEE role. JWT `sub` is the stable user UUID and is also the STOMP Principal name. Token lifetime is 3600 seconds. Login verifies BCrypt, with a dummy hash verification for unknown usernames. No registration, refresh or server-side logout endpoint exists.

REST is stateless and uses no cookie/session authentication. CSRF is disabled for these bearer-only APIs because browsers do not automatically attach the in-memory Authorization header. This would need reevaluation if cookie authentication were added. Nginx rejects nonempty foreign Origin headers; services do not enable CORS. `/ws` allows the exact localhost app origin and separately authenticates STOMP CONNECT. Minimal health endpoints return only service state; Actuator's other routes are not exposed through Nginx.

## REST reference

| Method / path | Access | Input / result |
| --- | --- | --- |
| POST /api/auth/login | Public | `{username,password}` -> 200 `{token,expiresAt,userId,username,displayName,role}`; expiresAt is epoch seconds; bad credentials 401 |
| GET /api/employees | Manager | 200 array `{id,username,displayName}` |
| GET /api/employees/{id} | Manager; also Task forwarding manager token | 200 employee or 404; managers are not valid employees |
| GET /api/tasks | Both | 200 task array, restricted to employee ownership |
| POST /api/tasks | Manager | Write DTO -> 201 View DTO |
| GET /api/tasks/{id} | Manager or owner | 200 View DTO or 404 |
| PUT /api/tasks/{id} | Manager | Complete Write DTO with expected `version` -> 200; handles assignment/reassignment explicitly through assignedTo |
| PATCH /api/tasks/{id}/status | Employee owner only | `{status,version}` -> 200 View DTO |
| DELETE /api/tasks/{id}?version=N | Manager | TODO only -> 204; 409 if active/completed/stale |
| GET /api/tasks/report | Manager | Same filters as list -> CSV attachment; 502 function error, 503 connection/unavailable, 504 recognized timeout |
| GET /api/notifications | Both, own user only | 200 array `{id,taskId,type,message,createdAt,readAt}` |
| PATCH /api/notifications/{id}/read | Owner only | 200 updated notification; idempotent, another user gets 404 |
| PATCH /api/notifications/read-all | Both, own user only | 204 |
| GET /api/activity | Manager | 200 array `{eventId,taskId,actorId,actor,type,title,timestamp,details}`; details is a JSON snapshot encoded as a string |

Task list/report filters: `status`, `priority`, `category`, `assignedTo` (UUID). Employees cannot expand scope by supplying an assignee. Activity filters: `taskId`, `type`, `from`, `to`; ISO timestamps delimit inclusive event time. Lists are unpaginated, newest first with a stable ID tie-breaker. Dashboard counts derive from the complete authorized task list; frontend filtering also calls the filtered list API. `/report` is a literal mapping and wins over `/{id}`.

Write DTO: `{title,description,category,priority,assignedTo,dueDate,version}`. Title is required, trimmed, max 160; description is non-null and max 4000; category and priority must be valid enum values. Version is mandatory on edit; creation ignores it. Assignee is optional but must resolve to an existing employee. View adds `id,status,assigneeName,createdBy,createdAt,updatedAt,completedAt`; version is the persisted JPA optimistic version. Task timestamps are normalized to PostgreSQL microsecond precision before returning/comparing them, avoiding round-trip drift and phantom due-date updates. Technical IDs never come from caller-supplied creator/recipient/actor fields.

Categories: RESTOCKING, EXPIRY_CHECK, PRICE_UPDATE, CLEANING, INVENTORY_CHECK, OTHER. Priorities: LOW, MEDIUM, HIGH. Statuses: TODO, IN_PROGRESS, COMPLETED. Only the current assigned employee starts/completes in that order. Managers may edit details of TODO/IN_PROGRESS tasks, reassign only TODO, delete only TODO. Completed tasks are immutable. A no-op PUT changes no version and emits no event. Same assignee causes no additional assignment notification. Unassigning a TODO task emits TASK_ASSIGNED with a null assignee but sends no personal notification.

Auth HTTP validation has 3-second connection / 8-second read timeouts. An invalid/missing employee maps to 400, unavailable validation to 503. Report reads tasks through TaskService, then calls Nuclio outside the read transaction using those same HTTP timeouts. No service reads another service's database.

## RabbitMQ commands and reliability

`TaskService` publishes an internal Spring `CommittedTaskEvent` while its database transaction is active. The event registers a transactional listener; broker I/O has not happened yet. After successful commit, `service/EventPublisher.java` executes through `@TransactionalEventListener(AFTER_COMMIT)` and attempts Kafka and Rabbit independently. Rollback does not execute this listener. Rabbit's durable direct exchange `retailflow.notifications` routes `notification.create` to `retailflow.notification.queue`. Rejected commands use exchange `retailflow.notifications.dlx`, route `notification.dead` and queue `retailflow.notification.dlq`.

Wire JSON is independent of Java type headers:

```json
{"messageId":"UUID","taskId":"UUID","recipientId":"UUID","type":"TASK_ASSIGNED","message":"Assigned to you: Check dairy","timestamp":"2026-11-30T12:00:00Z"}
```

Assignment/reassignment notifies the new assignee; completion notifies `createdBy`, the manager who created the task. Persistent AMQP properties, mandatory routing, correlated publisher confirms and return checks detect broker rejection/unroutable messages. Failures log the unique message ID after commit, without claiming the task rolled back. The API can still return success for the saved task. There is no automatic durable publication retry/outbox.

The notification listener parses/validates raw JSON bytes, so producers need no shared Java classes. Invalid commands are nonretryable and rejected to DLQ. Other failures have three total attempts with bounded exponential backoff (500 ms, 1000 ms). Exhaustion rejects without requeue. Its separate proxied transactional service uses PostgreSQL `INSERT ... ON CONFLICT(message_id) DO NOTHING`; transaction commit precedes return. Only newly inserted messages cause a personal STOMP push; duplicates do not push again. Rabbit AUTO ACK occurs after the listener returns. A failure before commit leaves the command unacknowledged/retryable. A failure after commit can cause redelivery, safely deduplicated.

The DB/broker gap is real: a crash or outage after task commit but before confirmed publish can lose work. Confirm timeouts can leave delivery uncertain and partial cross-broker success is possible. Consumer idempotency does not make publication atomic or exactly once.

## Kafka event stream

Kafka uses one KRaft broker/controller, one partition and replication factor 1. The explicit topic `retailflow.task.events` retains data for seven days. Task events use `taskId` as key and contain `{eventId,taskId,actorId,actor,type,title,timestamp,details}`. `details` is the complete task View snapshot, so deleted task history needs no task join.

Types are TASK_CREATED, TASK_UPDATED, TASK_ASSIGNED, TASK_STARTED, TASK_COMPLETED and TASK_DELETED. Creating an assigned task produces CREATED then ASSIGNED; editing details and assignment produces UPDATED then ASSIGNED. No-op updates produce neither. The internal events register during the transaction; Kafka records are sent by the after-commit listener. One partition preserves append order, not a global order of concurrent requests or commits across replicas.

Activity group `retailflow-activity` uses String deserialization, validates JSON and inserts once by `eventId`. Its transactional persistence completes before the listener returns; auto-commit is disabled and RECORD acknowledgement advances offsets afterward. Transient failure gets two retries after the initial attempt. Invalid JSON/contract is nonretryable. Exhaustion publishes the original record to `retailflow.task.events.DLT`; failed DLT publication raises an error rather than discarding the record. Replay can re-deliver past events, which the database deduplicates. DLT and DLQ records require operator review; scripts do not silently purge them.

RabbitMQ is a work queue: successful acknowledgement removes a command from active work. Kafka retains an ordered log independently of consumer progress, enabling replay. Both are single-node local demonstrations without HA or atomic cross-system publishing.

## WebSocket and browser lifecycle

Native WebSocket/STOMP uses `/ws`, without SockJS. Shell sends the bearer token only in STOMP CONNECT headers. The inbound interceptor validates JWT and sets the UUID Principal before processing other frames. It allows exactly SUBSCRIBE `/user/queue/notifications`, unsubscribe/disconnect and heartbeats. Client SEND, alternative destinations and impersonation subscriptions are denied. SessionGuard closes unauthenticated sockets after ten seconds and expired sessions within its one-second sweep; inbound frames also check expiry. Heartbeats keep the Nginx tunnel alive. No tokens appear in URLs.

Notification persistence precedes best-effort personal push. The shell subscribes before fetching the REST inbox on initial connection and reconnect, merges incoming IDs, displays unread counts/toasts, and supports mark-one/all-read. Logout/unmount closes the client, token expiry logs the browser out and server expiry independently closes the socket. A full browser refresh intentionally loses the in-memory token.

Assignment/completion messages increment a shell-owned refresh counter passed to Tasks as optional `taskRefreshVersion`. Tasks refetches its filtered list and authorized totals, preserving filter state and an open edit draft. CONNECT/reconnect also triggers a refresh for missed changes. Every read uses the current bearer token; notification contents are not inserted into the task list. There is no polling or additional broker. Only recipients get this signal: a former assignee or another user receiving no notification can use Refresh.

## Runtime micro frontends

Each frontend has a separate manifest, included lockfile, Vite federation configuration, production build and static Nginx image. Shell lazily imports `tasks/App` and `activity/App` from production `remoteEntry.js` endpoints. There are no build-time source imports across apps. React/ReactDOM 19.2.4 and Router 7.18.7 are singleton shares; the structural `MfeProps` contract passes a Session and onUnauthorized callback. Task/activity own their data requests. Shell owns browser routing, auth state and STOMP. Request sequence guards prevent slower, superseded filter responses from replacing current results.

Gateway routes `/mfe/tasks/` and `/mfe/activity/` with stripped prefixes to the corresponding static containers; Vite bases retain those prefixes for runtime chunks. Entry documents/manifests are served without storage caching, assets revalidate, and missing remote assets return 404. Only shell has SPA fallback. `/tasks?task=UUID` and `/activity?taskId=UUID` preserve typed application navigation and can be refreshed after reauthentication. Rebuilding a remote does not require rebuilding shell:

```sh
docker compose build tasks-mfe
docker compose up -d --no-deps tasks-mfe
# Wait for health and Nginx DNS refresh (up to 10 seconds), then reload the app.
```

## Real FaaS and deployment

`functions/csv/handler.py` uses Python 3.12 standard-library code. It validates input, caps 10000 rows, emits comma-separated UTF-8 with BOM and protects formula/control-leading text with an apostrophe. There are no DB connections, network clients or web frameworks. Task sends manager-authorized, filtered records and returns the CSV attachment; function errors have no local export fallback.

The Task REST client can serialize `Instant` values as Unix numbers. The function therefore normalizes `createdAt`, `dueDate` and `completedAt`: epoch seconds, contemporary epoch milliseconds (absolute value at least 100 billion) and timezone-aware ISO strings become ISO 8601 UTC with `Z`. Fractional microseconds are retained when present; nulls stay empty. Invalid/nonfinite timestamps are rejected. This affects CSV only. UI/API enum values and Auth's epoch-seconds `expiresAt` stay unchanged. README describes importing comma/UTF-8 files into Excel under different regional separators.

`scripts/retailflow.py` resolves the dashboard digest through Quay, submits source through Nuclio's asynchronous local API and polls until the desired source is `ready`. A 504 response is followed by state inspection rather than duplicate submission; an old ready source is not accepted. The manifest joins the project network, giving Task stable DNS `nuclio-nuclio-retailflow-csv:8080`. Repeated start preserves env/keys/data and uses PUT for updates. Dashboard Docker socket access grants host-administrator power; it is a localhost development facility.

The verified dashboard is `quay.io/nuclio/dashboard:1.16.9-amd64@sha256:d1cf695210a057012e06e4713d9b24172fe32b618b931d6c9dc50b47d37358e2`. The function's HTTP trigger sets `attributes.disablePortPublishing: true`, supported by Nuclio's local platform. Actual inspection confirms no published function port. Docker Desktop did not honor the bridge publishing default for Nuclio's explicit binding, so that default is only defensive configuration, not the exposure control. Deployment fails closed if any function port is published. Dashboard readiness uses its root HTTP page and the image's own internal readiness healthcheck; `/api/healthz` is not a Nuclio dashboard route.

Nginx resolves Docker DNS every ten seconds with upstream zones, explicitly round-robins two Task instances and preserves Authorization/forwarded headers. Task adds distinct `X-Instance-Id` values. No sticky sessions are used. Safe requests can retry connection errors/timeouts; `non_idempotent` retry is deliberately not enabled. Every container is isolated under Compose project/network `retailflow`. No application service/database ports are published. Named volumes preserve state. No normal stop/reset action deletes unrelated resources.

Budgets: five JVM containers at 448 MiB each, each `-Xms32m -Xmx192m`, metaspace 128 MiB, code cache 48 MiB, two active processors, 24 servlet threads, three Hikari connections. Kafka heap 256 MiB/container 640 MiB; PostgreSQL 256 MiB; RabbitMQ 384 MiB; dashboard 384 MiB; function 128 MiB; static frontends/gateway 104 MiB total. The complete-stack snapshot on 2026-11-30 after acceptance traffic totaled **2028.8 MiB (1.98 GiB)**, including the platform auxiliary: JVMs 257–300 MiB each, Kafka 377.5 MiB, RabbitMQ 84.4 MiB, dashboard 66.8 MiB, PostgreSQL 64.9 MiB and function 40.8 MiB. After a controlled shutdown and laptop reboot, the 2026-12-01 snapshot totaled **2216 MiB (2.16 GiB)**, with JVMs at 286–315 MiB each and Kafka at 406.2 MiB. All required containers were healthy, with no OOM kills or automatic restarts. These are snapshots, not a measured production peak or capacity guarantee. Builds and Testcontainers tests run sequentially; Docker builds share a project-named Maven cache. Nuclio 1.16.9 also creates the shared platform storage-reader helper (under 2 MiB in both snapshots); normal project stop leaves that shared helper alone and preserves platform configuration.

## Models and reproducible rendering

| Model | PlantUML source | Rendered SVG |
| --- | --- | --- |
| UML use cases | [uml-use-case.puml](diagrams/uml-use-case.puml) | [View](diagrams/uml-use-case.svg) |
| UML domain/classes and code detail | [uml-domain.puml](diagrams/uml-domain.puml) | [View](diagrams/uml-domain.svg) |
| UML assignment sequence | [uml-assignment-sequence.puml](diagrams/uml-assignment-sequence.puml) | [View](diagrams/uml-assignment-sequence.svg) |
| UML completion sequence | [uml-completion-sequence.puml](diagrams/uml-completion-sequence.puml) | [View](diagrams/uml-completion-sequence.svg) |
| UML state machine | [uml-task-state.puml](diagrams/uml-task-state.puml) | [View](diagrams/uml-task-state.svg) |
| C4 system context | [c4-context.puml](diagrams/c4-context.puml) | [View](diagrams/c4-context.svg) |
| C4 containers | [c4-containers.puml](diagrams/c4-containers.puml) | [View](diagrams/c4-containers.svg) |
| C4 Task component | [c4-task-components.puml](diagrams/c4-task-components.puml) | [View](diagrams/c4-task-components.svg) |
| C4 Notification component | [c4-notification-components.puml](diagrams/c4-notification-components.puml) | [View](diagrams/c4-notification-components.svg) |
| C4 deployment | [c4-deployment.puml](diagrams/c4-deployment.puml) | [View](diagrams/c4-deployment.svg) |

Run `python scripts/render-diagrams.py` to render all models, or pass basenames to render selected models. It pins `plantuml/plantuml:1.2026.10` and C4-PlantUML v2.14.0, with Graphviz in the container. A compatibility patch adds `$` to three legacy C4 globals without changing their meaning. Only diagram/library paths are mounted; rendering uses no network. Initial image/library downloads need access. No IDE plugin or host Graphviz is required.

The tutorial renderer uses project-local pinned tools:

```sh
python -m pip install --target .local/doc-tools -r scripts/requirements-docs.txt
python scripts/render-tutorial.py
```

It renders the three explicit Markdown pages, checks code width and verifies the PDF page count. Rendered artifacts are included for readers who do not need to regenerate them.

## Version sources and practical limits

Pins were checked against [Spring Boot releases](https://spring.io/blog/2026/03/26/spring-boot-3-5-13-available-now), [Testcontainers releases](https://github.com/testcontainers/testcontainers-java/releases), the npm registry, [federation documentation](https://module-federation.io/integrations/build-tool/vite.html) and [plugin release](https://github.com/module-federation/vite/releases/tag/1.25.1). React/ReactDOM 19.2.4 and Router 7.18.7 are aligned across all apps. Broker images follow the official [RabbitMQ tags](https://hub.docker.com/_/rabbitmq/) and [Kafka Docker guide](https://kafka.apache.org/39/getting-started/docker/). Nuclio behavior was checked against [1.16.9 source](https://github.com/nuclio/nuclio/tree/1.16.9/pkg/platform/local) and actual invocation. Dependency audits are dated evidence in TESTING.md.

Remaining limitations: single-node brokers/DB and a single notification replica are not HA; there is no outbox, distributed transaction or global concurrent event order; history/inbox lists are unpaginated; localhost HTTP, public demo passwords and local mounted signing material are not production security. Dependency audits are a point-in-time check. The complete acceptance status is maintained in TESTING.md.
