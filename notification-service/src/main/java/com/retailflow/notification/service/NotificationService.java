package com.retailflow.notification.service;

import com.retailflow.notification.repository.NotificationRepository;
import com.retailflow.notification.dto.NotificationDtos.*;
import com.retailflow.notification.mapper.NotificationMapper;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service @Transactional
public class NotificationService {
    private final NotificationRepository repository;
    private final JdbcTemplate jdbc;
    public NotificationService(NotificationRepository repository,JdbcTemplate jdbc) {
        this.repository=repository;
        this.jdbc=jdbc;
    }
    public View persist(Command c) {
        Instant now=Instant.now();
        int count=jdbc.update("INSERT INTO notifications(id,message_id,task_id,recipient_id,type,message,created_at,processed_at) VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(message_id) DO NOTHING",
        c.messageId(),c.messageId(),c.taskId(),c.recipientId(),c.type(),c.message(),java.sql.Timestamp.from(c.timestamp()),java.sql.Timestamp.from(now));
        return count==0?null:new View(c.messageId(),c.taskId(),c.type(),c.message(),c.timestamp(),null);
    }
    @Transactional(readOnly=true) public List<View> list(UUID user) {
        return repository.findByRecipientIdOrderByCreatedAtDesc(user).stream().map(NotificationMapper::view).toList();
    }
    public View read(UUID id,UUID user) {
        var n=repository.findByIdAndRecipientId(id,user).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found"));
        if(n.readAt==null)n.readAt=Instant.now();
        return NotificationMapper.view(n);
    }
    public void readAll(UUID user) {
        repository.readAll(user);
    }
}
