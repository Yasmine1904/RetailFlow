package com.retailflow.activity.service;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class ActivityConsumerTest {
    @Test void poisonEventNeverReachesDatabase() {
        var service=mock(ActivityService.class);
        try(var factory=Validation.buildDefaultValidatorFactory()) {
            var consumer=new ActivityConsumer(service,new ObjectMapper(),factory.getValidator());
            assertThrows(IllegalArgumentException.class,()->consumer.receive("{\"type\":\"INVENTED\"}"));
            verifyNoInteractions(service);
        }
    }
}
