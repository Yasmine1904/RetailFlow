package com.retailflow.task.repository;

import com.retailflow.task.entity.Task;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
public interface TaskRepository extends JpaRepository<Task,UUID>, JpaSpecificationExecutor<Task> {
}
