# Testing and acceptance

## Environment and evidence

Verified on Windows 10 with Java/Javac 21, Node 22.12.0/npm 10.9.0, Docker Desktop Linux engine 29.9.3 and Compose 5.7.0. Docker has four CPUs and 4.805 GiB VM memory. Maven Wrapper 3.3.4 uses Maven 3.9.11. Operations used authorized sessions; no global security, firewall, WSL or environment settings were changed. Git's ownership exception was scoped to this checkout. Nothing was staged, committed or pushed.

| Date/run | Executed result |
| --- | --- |
| 2026-11-30, full backend verification | Maven Wrapper `verify`: **23 tests, zero failures/errors/skips**, all four modules. Includes four PostgreSQL migration tests and real PostgreSQL/RabbitMQ delivery, duplicate and DLQ testing through Testcontainers. XML reports remain in each module's ignored `target/*-reports/`. |
| 2026-11-30, frontend/CSV/browser | Three `npm ci`/typecheck/test/build pipelines passed: four Node tests total. Five CSV Python tests and four production Chromium scenarios passed. npm audits reported zero vulnerabilities at that time. |
| 2026-11-30, distributed acceptance | Full smoke with `--brokers --faas-failure` passed: real delivery/history/export, backlog, duplicate replay, poison DLQ/DLT, bounded retries during consumer-DB outages and stopped-function 503. All four DB roles accessed only their own DB; cross-DB/maintenance access was denied. |
| 2026-11-30, concurrency/persistence | Two concurrent PUTs returned 200/409 with one version increment. No-op/same-assignee edits produced no extra event/notification. PowerShell setup/start/stop/smoke ran from another directory; exact task/version and notification/event IDs survived stop/start, with four unique seed tasks. A pending Rabbit command survived broker restart. |
| 2026-11-30, independent MFE deployment | Both remote images were rebuilt and containers recreated while shell's container stayed unchanged. The subsequent browser suite loaded real remoteEntry/chunks and passed. |
| 2026-12-01, laptop-reboot revalidation | Startup reused 65 cached steps without Maven compilation/download lines. Three named volumes and exact `.env`/RSA bytes were preserved. Stable user/task IDs remained. API smoke, five CSV tests and read-only Chromium checks for all four accounts passed; existing rows remained unchanged. Direct Nuclio HTTP covered Unicode, CSV escaping/formula safety/nulls/timestamp and invalid-payload 400. |
| 2026-12-01, final polish | Three frontend pipelines passed again, with **four Node tests** and zero reported npm vulnerabilities. **Seven CSV tests** passed, including epoch seconds/milliseconds, offsets, UTC output and invalid dates. **One deployment regression test** passed for a 504 followed by late readiness, without duplicate submission or accepting old source. Runtime smoke and all **four updated Chromium scenarios** passed. Tasks MFE was rebuilt once more for the export-error fallback; the final browser rerun passed in 44.9 seconds with runner exit code 0, including an HTML gateway-error response followed by a real Nuclio download. Direct internal Nuclio HTTP also verified seconds/milliseconds/offset conversion, CSV escaping/Unicode/formula safety and invalid-date 400. |

The final polish changes frontend code, the Nuclio handler, deployment tooling and docs. Java application source is unchanged; the 23-test backend result is dated 2026-11-30, not presented as a fresh rerun. Source/log audits found no generated passwords, private keys or JWT strings in public files/backend logs. Expected retry and denied-STOMP logs remain visible.

## Reproduce the checks

Select Java 21 for this terminal. Keep the demo stopped during Testcontainers work, then restart it before browser/API tests:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:MAVEN_USER_HOME = "$PWD\.local\maven-user"
python scripts/retailflow.py stop
./mvnw.cmd -B '-Dmaven.repo.local=.local/m2' verify
python scripts/check-frontends.py
python -m unittest discover -s functions/csv -v
python -m unittest discover -s scripts/tests -v
python scripts/retailflow.py start
python scripts/browser-test.py
python scripts/smoke_test.py --brokers --faas-failure
python scripts/verify-isolation.py
python scripts/verify-concurrency.py
python scripts/verify-broker-persistence.py
python scripts/verify-persistence.py
```

Linux/macOS: use Java 21, `sh mvnw` and `python3`. The Unix wrapper was executed in Git Bash with Java 21/Maven 3.9.11; shell syntax and LF were checked. Separate Linux/macOS **host** acceptance has not been run. Application containers run on Linux.

Run checks sequentially. Full smoke pauses Notification, temporarily revokes only the two consumer DB logins and stops the function; `finally` restores access/services. It removes only captured fixture task IDs and associated inbox/history rows. DLQ/DLT evidence and Kafka log records remain. Do not run these failure-injection checks during browser tests. Docker artifact builds use `-DskipTests`; the separate Maven `verify` result above has zero skipped tests.

PowerShell wrappers resolve `$PSScriptRoot`. If local script policy restricts them, use the Python entry points. The wrapper acceptance test used `RemoteSigned` only in authorized child processes, without changing user/machine policy.

For Kafka commands entered directly in Git Bash, prevent MSYS rewriting Linux paths:

```sh
MSYS_NO_PATHCONV=1 docker compose exec -T kafka env KAFKA_HEAP_OPTS="-Xms32m -Xmx96m" /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 --list
```

This command was executed in Git Bash during final polish and listed the task-events topic and its DLT successfully.

## Acceptance matrix

| Requirement | Observed behavior and evidence |
| --- | --- |
| Secured REST | Valid login works; missing/bad/expired JWT, wrong issuer/audience and missing audience are rejected. Wrong role is 403; another user's task/notification ID is hidden with 404. |
| Task rules | Required/invalid fields, invalid/nonemployee assignee, unassigned-task ownership, forward-only transitions, completedAt, completed immutability and TODO-only reassignment/deletion are covered. Stale versions return 409. Missing version, unsupported method/media and unknown route keep 400/405/415/404 JSON errors. |
| Service/data boundaries | Four executable modules, five JVM containers including Task replicas, four separately owned logical DBs and no cross-service DB access. Flyway migrations validate; Hibernate does not create schema. |
| Nginx | Repeated real authenticated GETs observed both `task-1` and `task-2`, consistent shared data and identical Task image IDs. |
| RabbitMQ | Assignment/completion delivery, durable backlog/recovery, duplicate-message suppression, poison DLQ and bounded transient retry passed. Pending work survived a broker restart before consumer delivery. |
| Kafka | All six task event types persisted, including deleted-task history. Duplicate eventId replay creates one row; invalid/exhausted events reach DLT. |
| FaaS/CSV | Real Nuclio function is invoked internally from Task. Manager-only export, UTF-8 BOM, commas/quotes/newlines/Unicode, formula protection and nulls passed. Stopped function returns 503; invalid direct payload returns 400. CSV date comparisons now verify readable UTC equals the task timestamps. |
| Personal STOMP | Separate contexts show personal live updates and no cross-user task visibility. Invalid CONNECT, arbitrary/foreign SUBSCRIBE and SEND are rejected. A valid short-lived JWT connected, then server expiry closed its socket with 1008. Logout closes the socket; offline reconnect retrieves missed notifications. |
| Live task refresh | Updated browser test receives assignment, sees the task/count without Refresh and retains category/priority selections. Employee start/complete refreshes its own view; completion notification refreshes manager card/count. Reconnect recovers the missed task as well as its inbox entry. Only the test's own notification is marked read. |
| Micro frontends/UI | Real production remoteEntry/chunks load at runtime, missing assets return 404, Activity is role-restricted, direct refresh requires reauthentication and routes recover. Filters keep API enum values while showing readable labels. Editing, confirmation, Escape, CSV download and 390-pixel layout passed. |
| Models/tutorial | Ten PlantUML/C4 sources have rendered SVGs. Affected models distinguish Nginx asset routing, logical databases/storage mounts and internal events versus AFTER_COMMIT execution. Tutorial PDF is three pages, with matching Markdown/code/commands and visual inspection. |

Lists are unpaginated for the small demo. Dashboard counts use the full authorized list; filters constrain displayed tasks/export. A notification refresh uses the same REST authorization, not task data copied from the notification. A user receiving no relevant notification may use Refresh.

## Independent startup and fresh-install scope

During final polish, the five JVM containers were stopped, keeping PostgreSQL/RabbitMQ/Kafka/Nuclio available. Auth was started alone and authenticated a manager. Notification then served personal REST with Auth/Task/Activity stopped, using PostgreSQL/RabbitMQ and the public key. Activity served manager REST with other apps stopped, using PostgreSQL/Kafka. Each Task replica was started separately with Auth/DB/brokers; Notification and Activity stayed stopped, and the expected instance header was observed. All apps were restored and healthy before smoke/browser tests. No data volume was replaced.

**Full clean-room fresh-install re-verification: pending.** A second default deployment would share fixed localhost ports, the `retailflow` network/project and Nuclio's platform storage/function names, and duplicate the stack on an 8 GB host. A proper full fresh check needs an isolated Docker context/VM or reviewed isolation overrides. Existing data was not reset or swapped to imitate a fresh install. The earlier Testcontainers tests used fresh disposable PostgreSQL databases, proving migrations; they do not prove a separate clean-room Nuclio/full-stack installation of this polish revision.

## Broker demonstration

The tutorial stops the consumer, leaving RabbitMQ and Task running:

```sh
docker compose stop notification-service
# Alex creates a task assigned to Maria; queue Ready increases.
docker compose start notification-service
docker compose logs --tail 40 notification-service
```

The automated check observes queue counts through the management API, then confirms persistence/deduplication. The browser independently verifies live/reconnect behavior. Publisher confirm, consumer ACK and user readAt are separate stages. Idempotence and retention do not close the DB/broker publication gap or provide exactly-once delivery.

## Resources, artifacts and review

Recorded complete-stack snapshots, including the Nuclio helper:

| Run | Container sum | Notes |
| --- | --- | --- |
| 2026-11-30 | 2028.8 MiB / 1.98 GiB | JVMs 257–300 MiB, Kafka 377.5 MiB, RabbitMQ 84.4 MiB, PostgreSQL 64.9 MiB, dashboard 66.8 MiB, function 40.8 MiB. |
| 2026-12-01 reboot | 2216 MiB / 2.16 GiB | JVMs 286–315 MiB, Kafka 406.2 MiB. |
| 2026-12-01 polish runtime | 2171.2 MiB / 2.12 GiB | All 13 Compose services and function healthy; no OOM or automatic restarts. |
| 2026-12-01 final review | 2124 MiB / 2.07 GiB | Same health checks after the final browser run; original row fingerprints matched exactly, with no residual test fixtures. |

These are snapshots, not a production peak. JVM heap is 192 MiB, Kafka heap 256 MiB; threads and connection pools are bounded. Build/test stages run sequentially.

```sh
docker compose ps
docker stats --no-stream
docker inspect nuclio-nuclio-retailflow-csv --format '{{json .NetworkSettings.Ports}}'
```

Only localhost 8080/15672/8070 are explicitly published. Function ports are `{}`. Normal stop preserves volumes and stops the 13 Compose services plus the guarded function. Nuclio's small shared storage-reader helper may remain running. AIssociation's original container ID/stopped state/FinishedAt are unchanged; its DB was not accessed.

Render diagrams with `python scripts/render-diagrams.py` (optional basenames select affected models). Render the tutorial with `python scripts/render-tutorial.py`; pinned project-local tool installation is documented in ARCHITECTURE.md.

The five affected SVGs and all three tutorial PDF pages were visually inspected after regeneration. Desktop login/tasks and the narrow Activity layout were also inspected. The final audit covered 183 public files, matching lockfiles, local documentation links and ignored build/secret files; Git's index remained empty.

Before publication, review source, lockfiles, models, PDF and this dated record. `.env`, keys, caches, `.idea`, builds and browser artifacts are ignored/excluded from Docker contexts; the Romanian guide stays outside the checkout. The public repository URL is correct, but this local revision is not published until owner review. No commit history, log or screenshot has been fabricated.
