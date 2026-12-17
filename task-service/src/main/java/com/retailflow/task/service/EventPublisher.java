package com.retailflow.task.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.kafka.core.KafkaTemplate;
import org.slf4j.*;
@Component
public class EventPublisher {
    private static final Logger log=LoggerFactory.getLogger(EventPublisher.class);
    private final RabbitTemplate rabbit;
    private final KafkaTemplate<String,String> kafka;
    private final ObjectMapper json;
    public EventPublisher(RabbitTemplate rabbit,KafkaTemplate<String,String> kafka,ObjectMapper json) {
        this.rabbit=rabbit;
        this.kafka=kafka;
        this.json=json;
    }
    @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
    public void afterCommit(CommittedTaskEvent e) {
        // Each broker is attempted independently. A failure cannot undo the committed task.
        try {
            Map<String,Object> event=new LinkedHashMap<>();
            event.put("eventId",e.eventId());
            event.put("type",e.type());
            event.put("timestamp",e.timestamp());
            event.put("actorId",e.actorId());
            event.put("actor",e.actor());
            event.put("taskId",e.task().id());
            event.put("title",e.task().title());
            event.put("details",e.task());
            kafka.send("retailflow.task.events",e.task().id().toString(),json.writeValueAsString(event)).get(5,TimeUnit.SECONDS);
        }
        catch(Exception failure) {
            log.error("AFTER_COMMIT Kafka publication failed eventId={} taskId={} cause={}",e.eventId(),e.task().id(),failure.getClass().getSimpleName());
        }
        if(e.recipient()==null)return;
        UUID messageId=UUID.randomUUID();
        try {
            String text=e.type().equals("TASK_COMPLETED")?"Completed: "+e.task().title():"Assigned to you: "+e.task().title();
            var command=Map.of("messageId",messageId,"taskId",e.task().id(),"recipientId",e.recipient(),"type",e.type(),"message",text,"timestamp",e.timestamp());
            var props=new MessageProperties();
            props.setContentType("application/json");
            props.setMessageId(messageId.toString());
            props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            var correlation=new CorrelationData(messageId.toString());
            rabbit.send("retailflow.notifications","notification.create",new Message(json.writeValueAsBytes(command),props),correlation);
            var confirm=correlation.getFuture().get(5,TimeUnit.SECONDS);
            if(!confirm.isAck() || correlation.getReturned()!=null)throw new IllegalStateException("Negative confirm or unroutable message");
        }
        catch(Exception failure) {
            log.error("AFTER_COMMIT RabbitMQ publication failed messageId={} taskId={} cause={}",messageId,e.task().id(),failure.getClass().getSimpleName());
        }
    }
}
