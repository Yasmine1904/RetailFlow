package com.retailflow.task.config;

import org.springframework.context.annotation.*;
import org.springframework.amqp.core.*;
import org.springframework.kafka.config.TopicBuilder;
import org.apache.kafka.clients.admin.NewTopic;
@Configuration
public class BrokerConfig {
    @Bean DirectExchange notificationsExchange() {
        return new DirectExchange("retailflow.notifications",true,false);
    }
    @Bean DirectExchange deadExchange() {
        return new DirectExchange("retailflow.notifications.dlx",true,false);
    }
    @Bean Queue notificationQueue() {
        return QueueBuilder.durable("retailflow.notification.queue").deadLetterExchange("retailflow.notifications.dlx").deadLetterRoutingKey("notification.dead").build();
    }
    @Bean Queue deadQueue() {
        return QueueBuilder.durable("retailflow.notification.dlq").build();
    }
    @Bean Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationsExchange()).with("notification.create");
    }
    @Bean Binding deadBinding() {
        return BindingBuilder.bind(deadQueue()).to(deadExchange()).with("notification.dead");
    }
    @Bean NewTopic taskTopic() {
        return TopicBuilder.name("retailflow.task.events").partitions(1).replicas(1).config("retention.ms","604800000").build();
    }
    @Bean NewTopic taskDlt() {
        return TopicBuilder.name("retailflow.task.events.DLT").partitions(1).replicas(1).build();
    }
}
