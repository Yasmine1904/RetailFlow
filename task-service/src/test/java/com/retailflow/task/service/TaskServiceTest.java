package com.retailflow.task.service;

import com.retailflow.task.entity.Task;
import com.retailflow.task.entity.Task.*;
import com.retailflow.task.dto.TaskDtos.*;
import com.retailflow.task.repository.TaskRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class TaskServiceTest {
    @Mock TaskRepository repository;
    @Mock EmployeeClient employees;
    @Mock ApplicationEventPublisher events;
    @InjectMocks TaskService service;
    UUID manager=UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID maria=UUID.fromString("00000000-0000-0000-0000-000000000002");
    Jwt jwt(UUID user,String role) {
        return Jwt.withTokenValue("test").header("alg","RS256").subject(user.toString()).claim("role",role).claim("username",role.toLowerCase()).build();
    }
    Task task(Status status) {
        Task t=new Task();
        t.id=UUID.randomUUID();
        t.title="Check milk";
        t.description="";
        t.category=Category.EXPIRY_CHECK;
        t.priority=Priority.HIGH;
        t.status=status;
        t.assignedTo=maria;
        t.createdBy=manager;
        t.createdAt=Instant.now();
        t.updatedAt=t.createdAt;
        t.version=2;
        return t;
    }
    @Test void employeeStartsAndCompletesOnlyInOrder() {
        Task t=task(Status.TODO);
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        var started=service.transition(t.id,new Transition(Status.IN_PROGRESS,2L),jwt(maria,"EMPLOYEE"));
        assertEquals(Status.IN_PROGRESS,started.status());
        assertNull(started.completedAt());
        var completed=service.transition(t.id,new Transition(Status.COMPLETED,2L),jwt(maria,"EMPLOYEE"));
        assertEquals(Status.COMPLETED,completed.status());
        assertNotNull(completed.completedAt());
        verify(events,times(2)).publishEvent(any(CommittedTaskEvent.class));
    }
    @Test void skippingOrReversingStateIsConflict() {
        Task t=task(Status.TODO);
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.transition(t.id,new Transition(Status.COMPLETED,2L),jwt(maria,"EMPLOYEE"))).getStatusCode().value());
        verifyNoInteractions(events);
    }
    @Test void anotherEmployeeCannotReadOrStartTask() {
        Task t=task(Status.TODO);
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        var other=jwt(UUID.randomUUID(),"EMPLOYEE");
        assertEquals(404,assertThrows(ResponseStatusException.class,()->service.get(t.id,other)).getStatusCode().value());
        assertThrows(ResponseStatusException.class,()->service.transition(t.id,new Transition(Status.IN_PROGRESS,2L),other));
    }
    @Test void unassignedTaskCannotBeStarted() {
        Task t=task(Status.TODO);
        t.assignedTo=null;
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        assertThrows(ResponseStatusException.class,()->service.transition(t.id,new Transition(Status.IN_PROGRESS,2L),jwt(maria,"EMPLOYEE")));
    }
    @Test void staleVersionAndManagerProgressAreRejected() {
        Task t=task(Status.TODO);
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.transition(t.id,new Transition(Status.IN_PROGRESS,1L),jwt(maria,"EMPLOYEE"))).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->service.transition(t.id,new Transition(Status.IN_PROGRESS,2L),jwt(manager,"MANAGER"))).getStatusCode().value());
    }
    @Test void sameAssigneeAndFieldsAreNoOp() {
        Task t=task(Status.TODO);
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        service.update(t.id,new Write(t.title,t.description,t.category,t.priority,maria,null,2L),jwt(manager,"MANAGER"));
        verifyNoInteractions(events,employees);
        verify(repository,never()).flush();
    }
    @Test void completedTaskCannotBeEditedOrDeleted() {
        Task t=task(Status.COMPLETED);
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        assertThrows(ResponseStatusException.class,()->service.update(t.id,new Write("New",t.description,t.category,t.priority,maria,null,2L),jwt(manager,"MANAGER")));
        assertThrows(ResponseStatusException.class,()->service.delete(t.id,2,jwt(manager,"MANAGER")));
    }
    @Test void subMicrosecondDueDateDoesNotCreateAPhantomUpdate() {
        Task t=task(Status.TODO);
        t.dueDate=Instant.parse("2026-12-01T08:00:00.123456Z");
        when(repository.findById(t.id)).thenReturn(Optional.of(t));
        var result=service.update(t.id,new Write(t.title,t.description,t.category,t.priority,maria,
            Instant.parse("2026-12-01T08:00:00.123456789Z"),2L),jwt(manager,"MANAGER"));
        assertEquals(t.dueDate,result.dueDate());
        assertEquals(2,result.version());
        verifyNoInteractions(events,employees);
        verify(repository,never()).flush();
    }
    @Test void employeeCannotCreateOrEdit() {
        var input=new Write("New","",Category.OTHER,Priority.LOW,null,null,null);
        assertEquals(403,assertThrows(ResponseStatusException.class,()->service.create(input,jwt(maria,"EMPLOYEE"))).getStatusCode().value());
        verifyNoInteractions(repository,employees,events);
    }
}
