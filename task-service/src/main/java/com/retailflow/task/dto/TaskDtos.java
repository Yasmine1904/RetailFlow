package com.retailflow.task.dto;

import java.time.Instant;
import java.util.UUID;
import jakarta.validation.constraints.*;
import com.retailflow.task.entity.Task.*;
public final class TaskDtos {
    private TaskDtos() {
    }
    public record Write(@NotBlank @Size(max=160) String title, @NotNull @Size(max=4000) String description,
    @NotNull Category category, @NotNull Priority priority, UUID assignedTo, Instant dueDate, @PositiveOrZero Long version) {
    }
    public record Transition(@NotNull Status status, @NotNull @PositiveOrZero Long version) {
    }
    public record View(UUID id,String title,String description,Category category,Priority priority,Status status,
    UUID assignedTo,String assigneeName,UUID createdBy,Instant createdAt,Instant updatedAt,Instant dueDate,Instant completedAt,long version) {
    }
    public record Employee(UUID id,String username,String displayName) {
    }
}
