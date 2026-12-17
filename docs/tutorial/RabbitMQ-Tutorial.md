# Asynchronous Communication Between Spring Boot Microservices Using RabbitMQ

RetailFlow example: https://github.com/Yasmine1904/RetailFlow

## 1. Goal and setup

When Alex assigns a task to Maria, Task Service saves it and sends a notification command. Notification Service consumes the command, saves Maria's inbox entry and pushes it to her browser. This tutorial uses RetailFlow's actual services and code.

Requirements: Java 21, Python 3.12, Node 22.12/npm, OpenSSL and Docker's Linux engine. Follow the README startup steps. The app is at `http://localhost:8080`; RabbitMQ management is at `http://localhost:15672`. Broker credentials are generated in local `.env`. Demo app accounts `alex` and `maria` both use `Demo123!`. Commands run from the checkout. This local revision awaits review/publication before others can clone it.

```text
Task transaction
  -> internal Spring event
  -> commit
  -> AFTER_COMMIT listener -> RabbitMQ direct exchange
                              retailflow.notifications
                              route: notification.create
                                       |
                          retailflow.notification.queue
                                       |
                          Notification -> inbox DB -> STOMP
```

## 2. Declare durable routing

In `notification-service/src/main/java/com/retailflow/notification/config/RabbitConfig.java`, the queue includes a dead-letter route:

```java
@Bean Queue notificationQueue() {
    return QueueBuilder.durable("retailflow.notification.queue")
        .deadLetterExchange("retailflow.notifications.dlx")
        .deadLetterRoutingKey("notification.dead").build();
}
```

The durable direct exchange is `retailflow.notifications`; its `notification.create` binding selects this queue. Rejected commands go to `retailflow.notification.dlq` through the DLX above. Task's `config/BrokerConfig.java` declares the same topology, so either app may start first.

Each app reads broker settings from `application.yml` and Compose environment variables. RabbitMQ uses a dedicated non-guest account and a persistent named volume. Durable definitions survive broker restart; persistent message properties separately request storage of messages. Neither makes PostgreSQL and RabbitMQ one atomic transaction.

<!-- pagebreak -->

## 3. Send after the task commits

`task-service/src/main/java/com/retailflow/task/service/TaskService.java` publishes an internal `CommittedTaskEvent` while its transaction is active. This registers work; it does not send an AMQP message yet. The listener in `service/EventPublisher.java` executes only after successful commit:

```java
@TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
public void afterCommit(CommittedTaskEvent e) {
```

The command contains messageId, taskId, recipientId, type, message and UTC timestamp. Assignment targets the new employee; completion targets the creating manager. Assigning the same person again sends no extra notification. The producer uses plain JSON and these delivery safeguards:

```java
props.setContentType("application/json");
props.setMessageId(messageId.toString());
props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
var correlation=new CorrelationData(messageId.toString());
rabbit.send("retailflow.notifications","notification.create",
    new Message(json.writeValueAsBytes(command),props),correlation);
var confirm=correlation.getFuture().get(5,TimeUnit.SECONDS);
```

The following code checks `confirm.isAck()` and `correlation.getReturned()`. Mandatory routing/returns detect unroutable commands; confirms detect broker rejection. Timeouts and failures are logged with messageId/taskId. The task is already committed and remains saved. JSON bytes avoid shared Java classes and producer-specific type headers.

## 4. Persist before ACK

`notification-service/src/main/java/com/retailflow/notification/service/NotificationConsumer.java` validates raw JSON and calls a separate transactional bean:

```java
var saved=service.persist(command);
if(saved!=null)try {
    messaging.convertAndSendToUser(command.recipientId().toString(),
        "/queue/notifications",saved);
}
```

`NotificationService.persist` uses `INSERT ... ON CONFLICT(message_id) DO NOTHING`. Its proxy commits before returning. Duplicates return null and produce no extra push. The omitted catch logs push failure; the REST inbox still contains the saved entry.

Rabbit AUTO ACK follows successful listener return. A crash after DB commit but before ACK can redeliver the command; messageId uniqueness prevents duplicate effects. Invalid commands go directly to DLQ. Transient failures get three total attempts with bounded backoff, then rejection without requeue.

<!-- pagebreak -->

## 5. Backlog and recovery exercise

Open Alex and Maria in separate browser profiles. In Maria's notifications, check the live connection indicator. In RabbitMQ management, open Queues and Streams → `retailflow.notification.queue`. Check Durable and record Ready. Avoid Get Messages, which consumes pending work.

Stop only Notification Service:

```sh
docker compose stop notification-service
```

As Alex, create `RabbitMQ backlog demo` assigned to Maria. The task saves while Notification is unavailable. Refresh the queue page: Ready should rise by one. Maria may see a temporary connection error.

```sh
docker compose start notification-service
docker compose logs --tail 40 notification-service
```

After readiness, Ready should return to its baseline. Notification persists the command; Maria's reconnected shell fetches the inbox. Open the entry and mark it read. Maria can start and complete the task; Alex receives its completion notification. Live push is best effort, so a reconnect may recover an inbox entry without showing its original toast.

For automated delivery, duplicate, retry and DLQ checks:

```sh
python scripts/smoke_test.py --brokers
```

The script uses the real gateway and broker, pauses/resumes the consumer, sends one command twice and checks one row, tests invalid/transient failure handling, then removes only its own task-related fixtures. It also checks RetailFlow's Kafka stream.

## 6. Observations and limits

Observed on 2026-11-30: assignment delivery, backlog recovery, deduplication, invalid-message DLQ and bounded retry during a controlled consumer-DB outage passed. Browser checks verified personal live delivery and offline inbox recovery. Queue counts were checked through the management API; the GUI steps above expose the same behavior. See `docs/TESTING.md` for the dated evidence.

A publisher confirm means broker acceptance; a consumer ACK means delivery processing completed; readAt records the user's read action. These are separate stages.

RabbitMQ buffers work while consumers are unavailable. Confirms and idempotence reduce specific failure modes, but a crash between Task DB commit and publication can still lose a notification. There is no transactional outbox or exactly-once guarantee. This local demo uses one broker/consumer instance and localhost HTTP, with no HA or distributed atomicity.
