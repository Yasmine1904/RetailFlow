package com.retailflow.activity.mapper;

import com.retailflow.activity.entity.Activity;
import com.retailflow.activity.dto.ActivityDtos.View;
public final class ActivityMapper {
    private ActivityMapper() {
    }
    public static View view(Activity a) {
        return new View(a.eventId,a.taskId,a.actorId,a.actor,a.type,a.title,a.timestamp,a.details);
    }
}
