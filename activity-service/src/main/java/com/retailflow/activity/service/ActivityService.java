package com.retailflow.activity.service;

import com.retailflow.activity.dto.ActivityDtos.*;
import com.retailflow.activity.repository.ActivityRepository;
import com.retailflow.activity.mapper.ActivityMapper;
import com.retailflow.activity.entity.Activity;
import java.util.*;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
@Service @Transactional
public class ActivityService {
    private final JdbcTemplate jdbc;
    private final ActivityRepository repository;
    public ActivityService(JdbcTemplate jdbc,ActivityRepository repository) {
        this.jdbc=jdbc;
        this.repository=repository;
    }
    public void persist(Event e) {
        jdbc.update("INSERT INTO activity_events(event_id,task_id,actor_id,actor,type,title,timestamp,processed_at,details) VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT(event_id) DO NOTHING",
        e.eventId(),e.taskId(),e.actorId(),e.actor(),e.type(),e.title(),java.sql.Timestamp.from(e.timestamp()),java.sql.Timestamp.from(Instant.now()),e.details().toString());
    }
    @Transactional(readOnly=true)
    public List<View> list(UUID taskId,String type,Instant from,Instant to) {
        Specification<Activity> spec=(root,q,cb)-> {
            var p=new ArrayList<jakarta.persistence.criteria.Predicate>();
            if(taskId!=null)p.add(cb.equal(root.get("taskId"),taskId));
            if(type!=null && !type.isBlank())p.add(cb.equal(root.get("type"),type));
            if(from!=null)p.add(cb.greaterThanOrEqualTo(root.get("timestamp"),from));
            if(to!=null)p.add(cb.lessThanOrEqualTo(root.get("timestamp"),to));
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return repository.findAll(spec,Sort.by(Sort.Direction.DESC,"timestamp").and(Sort.by("eventId"))).stream().map(ActivityMapper::view).toList();
    }
}
