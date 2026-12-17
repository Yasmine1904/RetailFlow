package com.retailflow.notification.service;

import com.retailflow.notification.dto.NotificationDtos.Command;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.slf4j.*;
@Component
public class NotificationConsumer {
    private static final Logger log=LoggerFactory.getLogger(NotificationConsumer.class);
    private final NotificationService service;
    private final ObjectMapper json;
    private final Validator validator;
    private final SimpMessagingTemplate messaging;
    public NotificationConsumer(NotificationService service,ObjectMapper json,Validator validator,SimpMessagingTemplate messaging) {
        this.service=service;
        this.json=json;
        this.validator=validator;
        this.messaging=messaging;
    }
    @RabbitListener(queues="retailflow.notification.queue")
    public void receive(Message raw) {
        Command command;
        try {
            command=json.readValue(raw.getBody(),Command.class);
            if(command==null || !validator.validate(command).isEmpty())throw new IllegalArgumentException();
        }
        catch(Exception invalid) {
            throw new AmqpRejectAndDontRequeueException("Invalid notification JSON");
        }
        // The separate proxied service commits before returning. AUTO acknowledgement follows this method.
        var saved=service.persist(command);
        if(saved!=null)try {
            messaging.convertAndSendToUser(command.recipientId().toString(),"/queue/notifications",saved);
        }
        catch(Exception failure) {
            log.warn("Live push failed messageId={}; inbox remains available",command.messageId());
        }
    }
}
