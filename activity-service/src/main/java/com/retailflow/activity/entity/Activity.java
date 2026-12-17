package com.retailflow.activity.entity;

import java.util.UUID;
import java.time.Instant;
import jakarta.persistence.*;
@Entity @Table(name="activity_events")
public class Activity {
    @Id public UUID eventId;
    @Column(nullable=false) public UUID taskId;
    @Column(nullable=false) public UUID actorId;
    @Column(nullable=false) public String actor;
    @Column(nullable=false) public String type;
    @Column(nullable=false) public String title;
    @Column(nullable=false) public Instant timestamp;
    @Column(nullable=false) public Instant processedAt;
    @Column(nullable=false,columnDefinition="text") public String details;
}
