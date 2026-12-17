package com.retailflow.activity.repository;

import com.retailflow.activity.entity.Activity;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
public interface ActivityRepository extends JpaRepository<Activity,UUID>,JpaSpecificationExecutor<Activity> {
}
