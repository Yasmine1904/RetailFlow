package com.retailflow.notification.entity;

import java.util.UUID;
import java.time.Instant;
import jakarta.persistence.*;
@Entity @Table(name="notifications")
public class Notification {
    @Id public UUID id;
    @Column(nullable=false,unique=true) public UUID messageId;
    @Column(nullable=false) public UUID taskId;
    @Column(nullable=false) public UUID recipientId;
    @Column(nullable=false) public String type;
    @Column(nullable=false,length=500) public String message;
    @Column(nullable=false) public Instant createdAt;
    @Column(nullable=false) public Instant processedAt;
    public Instant readAt;
}
