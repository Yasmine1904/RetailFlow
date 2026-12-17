# RetailFlow

Employee task management for one supermarket. Managers create and assign tasks; employees start and complete their own work. The app includes personal notifications, task history and CSV export.

Four Java 21 / Spring Boot services sit behind Nginx. Task runs as two replicas sharing its database. RabbitMQ delivers notification commands; Kafka records task events; a real Nuclio function generates CSV. The React shell loads Tasks and Activity through runtime Module Federation.

[Architecture and API contracts](docs/ARCHITECTURE.md) · [Test results](docs/TESTING.md) · [RabbitMQ tutorial](docs/tutorial/RabbitMQ-Tutorial.md) · [Tutorial PDF](docs/tutorial/RabbitMQ-Tutorial.pdf)

## Requirements

- Docker Desktop with the Linux engine and Compose v2+, four CPUs and about 4.8 GiB VM memory. Measured full-stack snapshots are in TESTING.md. Builds run sequentially.
- Java 21, OpenSSL, Python 3.12+, Node 22.12+ and npm 10+. Maven Wrapper 3.3.4 uses pinned Maven 3.9.11.
- Internet access for the initial dependencies/images and an authorized Docker session. No firewall, WSL or global environment changes are needed.

## Start

From the checkout on Windows, select Java 21 for this terminal:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
python scripts/retailflow.py start
```

`start` runs idempotent setup, builds sequentially, deploys Nuclio and waits for health. To prepare local configuration separately, run `python scripts/retailflow.py setup`. PowerShell wrappers are available as `scripts/setup.ps1`, `start.ps1`, `stop.ps1` and `smoke-test.ps1`; each resolves the checkout from its own location. Use the Python commands if PowerShell script execution is restricted.

Linux/macOS or Git Bash, with Java 21 selected:

```sh
bash scripts/setup.sh
bash scripts/start.sh
```

Setup generates `.env` passwords and a 3072-bit RSA key in ignored `secrets/`: an encrypted PKCS12 keystore and public PEM. It preserves existing values and keys. Only Auth receives the private keystore/password. Setup resolves the exact Nuclio `1.16.9-amd64` dashboard image and pins its registry digest. Frontend lockfiles are included; builds use `npm ci`.

| URL | Purpose |
| --- | --- |
| http://localhost:8080 | App, REST API and WebSocket |
| http://localhost:15672 | RabbitMQ management; credentials in local `.env` |
| http://localhost:8070 | Nuclio dashboard |

These ports bind to loopback. Backend/database ports are internal. The Nuclio function uses `disablePortPublishing`; startup checks that it has no published host port. There are 13 Compose containers, one Nuclio-managed function and a small platform storage helper.

## Local demo accounts

These public credentials are for the local demo. The password for every account is `Demo123!`; the database stores BCrypt hashes.

| Username | Name | Role | Stable UUID suffix |
| --- | --- | --- | --- |
| alex | Alex | MANAGER | 0001 |
| maria | Maria | EMPLOYEE | 0002 |
| andrei | Andrei | EMPLOYEE | 0003 |
| elena | Elena | EMPLOYEE | 0004 |

User IDs follow `00000000-0000-0000-0000-00000000000N`. Flyway installs four stable seed tasks once.

Managers can edit task details, reassign/delete only To do tasks, view history and export CSV. In-progress tasks cannot be reassigned or deleted; completed tasks are immutable. Only the assigned employee can move a task from To do to In progress to Completed. Backend checks enforce these rules and personal data access.

JWTs stay in browser memory for 60 minutes. A full page reload requires login; internal navigation preserves the session. Logout closes STOMP. Assignment/completion notifications refresh the recipient's task list and summary counts while preserving filters. Reconnection also refreshes tasks and the inbox. Users who receive no notification can use Refresh.

## Build, test and stop

Run the expensive checks sequentially. Stop the demo before Testcontainers tests, then restart it before browser/API checks:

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
python scripts/retailflow.py stop
```

On Linux/macOS use `sh mvnw` and `python3`. Docker is required for integration tests. TESTING.md distinguishes executed checks from pending checks.

Normal stop preserves data, queues and event logs. It stops RetailFlow services and its function, leaving Nuclio's shared storage helper alone. PostgreSQL initialization runs only on an empty volume. Editing `.env` does not rotate passwords in existing database/broker volumes; preserve the original credentials or rotate them deliberately. There is no automatic volume reset.

## CSV and Excel

Export uses comma-separated UTF-8 with a BOM. Text cells are escaped and protected against spreadsheet formulas. CSV timestamps are ISO 8601 UTC (`Z`), including when Task sends Unix seconds or milliseconds; database/API timestamps remain unchanged.

If regional settings make Excel open the file in one column, use **Data → Get Data → From File → From Text/CSV**, choose **UTF-8** and **Comma**, then check the preview. Keep UUID and timestamp columns as Text when their exact representation matters. See [Microsoft's CSV import instructions](https://support.microsoft.com/en-us/excel/get-started/import-or-export-text-txt-or-csv-files).

## Troubleshooting

- Docker permission or dependency-download errors: use an authorized terminal and check network access.
- Git ownership warning: if this checkout is trusted, use a command-scoped exception such as `git -c safe.directory=E:/IdeaProjects/RetailFlow status`.
- Export fails: check Nuclio readiness and Task logs. Task has no local CSV fallback.
- Missing notifications: check the inbox, Rabbit queue/DLQ and consumer logs. Persistent REST data recovers missed live pushes.
- Remote load error: check `/mfe/tasks/remoteEntry.js`, `/mfe/activity/remoteEntry.js` and their chunks. Only shell routes have SPA fallback.
- Publication failure: Task logs `AFTER_COMMIT` and the event/message ID; the saved task remains committed.
- **Git Bash Kafka paths:** MSYS can rewrite `/opt/kafka/...` as a Windows path. Disable conversion for that command:

```sh
MSYS_NO_PATHCONV=1 docker compose exec -T kafka env KAFKA_HEAP_OPTS="-Xms32m -Xmx96m" /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 --list
```

PowerShell/Linux commands do not need that prefix. The Python smoke script constructs Docker arguments directly.

## Assignment mapping and limits

| Criterion | Implementation |
| --- | --- |
| Secured REST / microservices | Four independent Spring Boot services; JWT and ownership checks |
| Scalability / notifications | Nginx Task round-robin; personal STOMP |
| Broker / event streaming | RabbitMQ durable queue/DLQ; Kafka KRaft topic/DLT |
| FaaS | Nuclio 1.16.9 with Python 3.12 CSV function |
| Web app / micro frontends | React shell and two runtime federation remotes |
| Containers | Compose network and persistent named volumes |
| UML / C4 | Five UML and five C4 models, with rendered SVGs |
| Tutorial | RabbitMQ tutorial using https://github.com/Yasmine1904/RetailFlow |

This is a localhost HTTP demo. PostgreSQL, brokers and Notification are single instances. Lists are unpaginated. Without an outbox, a crash between task commit and broker publication can lose a notification/event; confirms and consumer idempotency do not provide distributed atomicity or exactly-once delivery.

Changes remain local for review. The unrelated `aissociation-db-1` stays stopped and its data is untouched. GitHub publication is a separate action after review.
