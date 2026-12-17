package com.retailflow.notification;

import com.retailflow.notification.dto.NotificationDtos.Command;
import com.retailflow.notification.repository.NotificationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.*;
import java.time.*;
import java.util.*;
import java.nio.file.*;
import java.security.KeyPairGenerator;
import static org.junit.jupiter.api.Assertions.*;
import static org.awaitility.Awaitility.await;
@SpringBootTest @Testcontainers
class DeliveryIT {
    @Container static PostgreSQLContainer<?> db=new PostgreSQLContainer<>("postgres:17.7-alpine");
    @Container static GenericContainer<?> rabbit=new GenericContainer<>("rabbitmq:4.1.8-management-alpine")
    .withEnv("RABBITMQ_DEFAULT_USER","integration").withEnv("RABBITMQ_DEFAULT_PASS","integration-test-only")
    .withExposedPorts(5672).waitingFor(Wait.forLogMessage(".*Server startup complete.*",1));
    static String publicKey() {
        try {
            var generator=KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var file=Files.createTempFile("retailflow-test-public-",".pem");
            file.toFile().deleteOnExit();
            Files.writeString(file,"-----BEGIN PUBLIC KEY-----\n"+Base64.getMimeEncoder(64,new byte[] {
                10
            }
            ).encodeToString(generator.generateKeyPair().getPublic().getEncoded())+"\n-----END PUBLIC KEY-----\n");
            return file.toUri().toString();
        }
        catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",db::getJdbcUrl);
        r.add("spring.datasource.username",db::getUsername);
        r.add("spring.datasource.password",db::getPassword);
        r.add("spring.rabbitmq.host",rabbit::getHost);
        r.add("spring.rabbitmq.port",()->rabbit.getMappedPort(5672));
        r.add("spring.rabbitmq.username",()->"integration");
        r.add("spring.rabbitmq.password",()->"integration-test-only");
        r.add("security.public-key",DeliveryIT::publicKey);
    }
    @Autowired RabbitTemplate template;
    @Autowired NotificationRepository repository;
    @Autowired ObjectMapper json;
    @Test void realBrokerPersistsOnceAndRoutesPoisonToDlq()throws Exception {
        var id=UUID.randomUUID();
        var command=new Command(id,UUID.randomUUID(),UUID.randomUUID(),"TASK_ASSIGNED","Integration task",Instant.now());
        var props=new MessageProperties();
        props.setContentType("application/json");
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        var message=new Message(json.writeValueAsBytes(command),props);
        template.send("retailflow.notifications","notification.create",message);
        template.send("retailflow.notifications","notification.create",message);
        await().atMost(Duration.ofSeconds(20)).until(()->repository.findById(id).isPresent());
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).until(()->repository.count()==1);
        template.send("retailflow.notifications","notification.create",new Message("{}".getBytes(),props));
        await().atMost(Duration.ofSeconds(15)).untilAsserted(()->assertNotNull(template.receive("retailflow.notification.dlq")));
    }
}
