package com.retailflow.notification.dto;

import java.util.UUID;
import java.time.Instant;
import jakarta.validation.constraints.*;
public final class NotificationDtos {
    private NotificationDtos() {
    }
    public record Command(@NotNull UUID messageId,@NotNull UUID taskId,@NotNull UUID recipientId,
    @NotBlank @Pattern(regexp="TASK_ASSIGNED|TASK_COMPLETED") String type,@NotBlank @Size(max=500) String message,@NotNull Instant timestamp) {
    }
    public record View(UUID id,UUID taskId,String type,String message,Instant createdAt,Instant readAt) {
    }
}
