package com.retailflow.activity.service;

import com.retailflow.activity.dto.ActivityDtos.Event;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;
import org.springframework.kafka.annotation.KafkaListener;
@Component
public class ActivityConsumer {
    private final ActivityService service;
    private final ObjectMapper json;
    private final Validator validator;
    public ActivityConsumer(ActivityService service,ObjectMapper json,Validator validator) {
        this.service=service;
        this.json=json;
        this.validator=validator;
    }
    @KafkaListener(topics="retailflow.task.events",groupId="retailflow-activity")
    public void receive(String raw) {
        Event event;
        try {
            event=json.readValue(raw,Event.class);
            if(event==null || !validator.validate(event).isEmpty())throw new IllegalArgumentException();
        }
        catch(Exception e) {
            throw new IllegalArgumentException("Invalid task event JSON");
        }
        service.persist(event);
        // Separate transactional proxy commits before the listener returns and offset advances.
    }
}
