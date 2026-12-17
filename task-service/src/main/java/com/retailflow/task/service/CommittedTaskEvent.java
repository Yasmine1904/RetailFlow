package com.retailflow.task.service;

import java.time.Instant;
import java.util.UUID;
import com.retailflow.task.dto.TaskDtos.View;
public record CommittedTaskEvent(UUID eventId,String type,Instant timestamp,UUID actorId,String actor,View task,UUID recipient) {
}
