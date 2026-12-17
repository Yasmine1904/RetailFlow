package com.retailflow.activity.dto;

import java.util.UUID;
import java.time.Instant;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;
public final class ActivityDtos {
    private ActivityDtos() {
    }
    public record Event(@NotNull UUID eventId,@NotNull UUID taskId,@NotNull UUID actorId,@NotBlank @Size(max=80) String actor,
    @NotBlank @Pattern(regexp="TASK_CREATED|TASK_UPDATED|TASK_ASSIGNED|TASK_STARTED|TASK_COMPLETED|TASK_DELETED") String type,
    @NotBlank @Size(max=160) String title,@NotNull Instant timestamp,@NotNull JsonNode details) {
    }
    public record View(UUID eventId,UUID taskId,UUID actorId,String actor,String type,String title,Instant timestamp,String details) {
    }
}
