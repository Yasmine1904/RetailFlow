package com.retailflow.task.service;

import com.retailflow.task.entity.Task;
import com.retailflow.task.entity.Task.*;
import com.retailflow.task.dto.TaskDtos.*;
import com.retailflow.task.repository.TaskRepository;
import com.retailflow.task.mapper.TaskMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Service
@Transactional
public class TaskService {
    private final TaskRepository tasks;
    private final EmployeeClient employees;
    private final ApplicationEventPublisher events;
    public TaskService(TaskRepository tasks,EmployeeClient employees,ApplicationEventPublisher events) {
        this.tasks=tasks;
        this.employees=employees;
        this.events=events;
    }
    private boolean manager(Jwt jwt) {
        return "MANAGER".equals(jwt.getClaimAsString("role"));
    }
    private UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
    // PostgreSQL stores microseconds; normalize before comparing or returning DTOs.
    private Instant timestamp(Instant value) {
        return value == null ? null : value.truncatedTo(ChronoUnit.MICROS);
    }
    private void managerOnly(Jwt jwt) {
        if(!manager(jwt)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Manager access required");
    }
    private Task accessible(UUID id,Jwt jwt) {
        Task t=tasks.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found"));
        if(!manager(jwt) && !user(jwt).equals(t.assignedTo)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Task not found");
        return t;
    }
    private void version(Task t,Long version) {
        if(version!=null && version<0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Version must not be negative");
        if(version==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Version required");
        if(t.version!=version) throw new ResponseStatusException(HttpStatus.CONFLICT,"Task changed; reload before retrying");
    }
    @Transactional(readOnly=true)
    public List<View> list(Jwt jwt,Status status,Priority priority,Category category,UUID assignee) {
        Specification<Task> spec=(root,q,cb) -> {
            var terms=new ArrayList<jakarta.persistence.criteria.Predicate>();
            if(!manager(jwt)) terms.add(cb.equal(root.get("assignedTo"),user(jwt)));
            else if(assignee!=null) terms.add(cb.equal(root.get("assignedTo"),assignee));
            if(status!=null) terms.add(cb.equal(root.get("status"),status));
            if(priority!=null) terms.add(cb.equal(root.get("priority"),priority));
            if(category!=null) terms.add(cb.equal(root.get("category"),category));
            return cb.and(terms.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return tasks.findAll(spec,Sort.by(Sort.Direction.DESC,"createdAt").and(Sort.by("id"))).stream().map(TaskMapper::view).toList();
    }
    @Transactional(readOnly=true) public View get(UUID id,Jwt jwt) {
        return TaskMapper.view(accessible(id,jwt));
    }
    public View create(Write input,Jwt jwt) {
        managerOnly(jwt);
        var employee=employees.resolve(input.assignedTo(),jwt.getTokenValue());
        Task t=new Task();
        t.id=UUID.randomUUID();
        t.createdAt=timestamp(Instant.now());
        t.updatedAt=t.createdAt;
        t.createdBy=user(jwt);
        t.status=Status.TODO;
        set(t,input,employee);
        tasks.saveAndFlush(t);
        emit(t,jwt,"TASK_CREATED",null);
        if(t.assignedTo!=null) emit(t,jwt,"TASK_ASSIGNED",t.assignedTo);
        return TaskMapper.view(t);
    }
    public View update(UUID id,Write input,Jwt jwt) {
        managerOnly(jwt);
        Task t=accessible(id,jwt);
        version(t,input.version());
        if(t.status==Status.COMPLETED) throw new ResponseStatusException(HttpStatus.CONFLICT,"Completed tasks are immutable");
        boolean reassigned=!Objects.equals(t.assignedTo,input.assignedTo());
        if(reassigned && t.status!=Status.TODO) throw new ResponseStatusException(HttpStatus.CONFLICT,"Only TODO tasks can be reassigned");
        boolean changed=!Objects.equals(t.title,input.title().trim()) || !Objects.equals(t.description,input.description())
        || t.category!=input.category() || t.priority!=input.priority() || !Objects.equals(t.dueDate,timestamp(input.dueDate()));
        if(!changed && !reassigned) return TaskMapper.view(t);
        var employee=reassigned ? employees.resolve(input.assignedTo(),jwt.getTokenValue()) : null;
        String oldName=t.assigneeName;
        set(t,input,employee);
        if(!reassigned)t.assigneeName=oldName;
        t.updatedAt=timestamp(Instant.now());
        tasks.flush();
        if(changed) emit(t,jwt,"TASK_UPDATED",null);
        if(reassigned) emit(t,jwt,"TASK_ASSIGNED",t.assignedTo);
        return TaskMapper.view(t);
    }
    private void set(Task t,Write i,Employee e) {
        t.title=i.title().trim();
        t.description=i.description();
        t.category=i.category();
        t.priority=i.priority();
        t.dueDate=timestamp(i.dueDate());
        t.assignedTo=i.assignedTo();
        t.assigneeName=e==null?null:e.displayName();
    }
    public View transition(UUID id,Transition input,Jwt jwt) {
        if(manager(jwt)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the assigned employee can progress tasks");
        Task t=accessible(id,jwt);
        version(t,input.version());
        boolean allowed=(t.status==Status.TODO && input.status()==Status.IN_PROGRESS) || (t.status==Status.IN_PROGRESS && input.status()==Status.COMPLETED);
        if(!allowed || t.assignedTo==null) throw new ResponseStatusException(HttpStatus.CONFLICT,"Invalid status transition");
        t.status=input.status();
        t.updatedAt=timestamp(Instant.now());
        if(t.status==Status.COMPLETED)t.completedAt=t.updatedAt;
        tasks.flush();
        emit(t,jwt,t.status==Status.COMPLETED?"TASK_COMPLETED":"TASK_STARTED",t.status==Status.COMPLETED?t.createdBy:null);
        return TaskMapper.view(t);
    }
    public void delete(UUID id,long version,Jwt jwt) {
        managerOnly(jwt);
        Task t=accessible(id,jwt);
        version(t,version);
        if(t.status!=Status.TODO)throw new ResponseStatusException(HttpStatus.CONFLICT,"Only TODO tasks can be deleted");
        emit(t,jwt,"TASK_DELETED",null);
        tasks.delete(t);
        tasks.flush();
    }
    private void emit(Task t,Jwt jwt,String type,UUID recipient) {
        events.publishEvent(new CommittedTaskEvent(UUID.randomUUID(),type,Instant.now(),user(jwt),jwt.getClaimAsString("username"),TaskMapper.view(t),recipient));
    }
}
