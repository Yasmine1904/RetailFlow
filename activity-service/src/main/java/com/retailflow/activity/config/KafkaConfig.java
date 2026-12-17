package com.retailflow.activity.config;

import org.springframework.context.annotation.*;
import org.springframework.kafka.config.*;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.FixedBackOff;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.clients.admin.NewTopic;
@Configuration
public class KafkaConfig {
    @Bean NewTopic taskTopic() {
        return TopicBuilder.name("retailflow.task.events").partitions(1).replicas(1).config("retention.ms","604800000").build();
    }
    @Bean NewTopic taskDlt() {
        return TopicBuilder.name("retailflow.task.events.DLT").partitions(1).replicas(1).build();
    }
    @Bean ConcurrentKafkaListenerContainerFactory<String,String> kafkaListenerContainerFactory(ConsumerFactory<String,String> consumer,KafkaTemplate<String,String> template) {
        var factory=new ConcurrentKafkaListenerContainerFactory<String,String>();
        factory.setConsumerFactory(consumer);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        var recoverer=new DeadLetterPublishingRecoverer(template,(r,e)->new TopicPartition("retailflow.task.events.DLT",r.partition()));
        recoverer.setFailIfSendResultIsError(true);
        var errors=new DefaultErrorHandler(recoverer,new FixedBackOff(500,2));
        errors.addNotRetryableExceptions(IllegalArgumentException.class);
        factory.setCommonErrorHandler(errors);
        return factory;
    }
}
