package com.retailflow.notification.repository;

import com.retailflow.notification.entity.Notification;
import java.util.*;
import org.springframework.data.jpa.repository.*;
public interface NotificationRepository extends JpaRepository<Notification,UUID> {
    List<Notification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId);
    Optional<Notification> findByIdAndRecipientId(UUID id,UUID recipientId);
    @Modifying @Query("update Notification n set n.readAt=CURRENT_TIMESTAMP where n.recipientId=:recipient and n.readAt is null") int readAll(UUID recipient);
}
