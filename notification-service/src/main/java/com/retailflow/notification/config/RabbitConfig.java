package com.retailflow.notification.config;

import java.util.Map;
import org.springframework.context.annotation.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.config.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.retry.policy.SimpleRetryPolicy;
@Configuration
public class RabbitConfig {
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
    @Bean SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connection) {
        var factory=new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connection);
        factory.setConcurrentConsumers(1);
        factory.setPrefetchCount(5);
        factory.setDefaultRequeueRejected(false);
        factory.setAdviceChain(RetryInterceptorBuilder.stateless().retryPolicy(new SimpleRetryPolicy(3,Map.of(AmqpRejectAndDontRequeueException.class,false),true,true))
        .backOffOptions(500,2,2000).recoverer(new RejectAndDontRequeueRecoverer()).build());
        return factory;
    }
}
