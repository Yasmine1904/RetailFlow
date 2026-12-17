package com.retailflow.notification.mapper;

import com.retailflow.notification.entity.Notification;
import com.retailflow.notification.dto.NotificationDtos.View;
public final class NotificationMapper {
    private NotificationMapper() {
    }
    public static View view(Notification n) {
        return new View(n.id,n.taskId,n.type,n.message,n.createdAt,n.readAt);
    }
}
