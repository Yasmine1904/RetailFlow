package com.retailflow.task.mapper;

import com.retailflow.task.entity.Task;
import com.retailflow.task.dto.TaskDtos.View;
public final class TaskMapper {
    private TaskMapper() {
    }
    public static View view(Task t) {
        return new View(t.id,t.title,t.description,t.category,t.priority,t.status,t.assignedTo,t.assigneeName,t.createdBy,t.createdAt,t.updatedAt,t.dueDate,t.completedAt,t.version);
    }
}
