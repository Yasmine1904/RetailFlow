package com.retailflow.task.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="tasks")
public class Task {
    @Id public UUID id;
    @Column(nullable=false) public String title;
    @Column(nullable=false,length=4000) public String description;
    @Enumerated(EnumType.STRING) @Column(nullable=false) public Category category;
    @Enumerated(EnumType.STRING) @Column(nullable=false) public Priority priority;
    @Enumerated(EnumType.STRING) @Column(nullable=false) public Status status;
    public UUID assignedTo;
    public String assigneeName;
    @Column(nullable=false) public UUID createdBy;
    @Column(nullable=false) public Instant createdAt;
    @Column(nullable=false) public Instant updatedAt;
    public Instant dueDate;
    public Instant completedAt;
    @Version public long version;
    public enum Category {
        RESTOCKING, EXPIRY_CHECK, PRICE_UPDATE, CLEANING, INVENTORY_CHECK, OTHER
    }
    public enum Priority {
        LOW, MEDIUM, HIGH
    }
    public enum Status {
        TODO, IN_PROGRESS, COMPLETED
    }
}
