package com.retailflow.notification.service;

import com.retailflow.notification.dto.NotificationDtos.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import java.util.UUID;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class NotificationConsumerTest {
    @Test void duplicateDoesNotPushAndMalformedMessageIsRejected()throws Exception {
        var service=mock(NotificationService.class);
        var push=mock(SimpMessagingTemplate.class);
        var json=new ObjectMapper().registerModule(new JavaTimeModule());
        try(var factory=Validation.buildDefaultValidatorFactory()) {
            var consumer=new NotificationConsumer(service,json,factory.getValidator(),push);
            var command=new Command(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),"TASK_ASSIGNED","Assigned",Instant.now());
            when(service.persist(any())).thenReturn(null);
            consumer.receive(new Message(json.writeValueAsBytes(command),new MessageProperties()));
            verifyNoInteractions(push);
            assertThrows(AmqpRejectAndDontRequeueException.class,()->consumer.receive(new Message("{}".getBytes(),new MessageProperties())));
        }
    }
}
