package com.retailflow.task.controller;

import com.retailflow.task.dto.TaskDtos.*;
import com.retailflow.task.entity.Task.*;
import com.retailflow.task.service.*;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.*;
@RestController @RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService tasks;
    private final ReportService reports;
    public TaskController(TaskService tasks,ReportService reports) {
        this.tasks=tasks;
        this.reports=reports;
    }
    @GetMapping public List<View> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(required=false) Status status,
    @RequestParam(required=false) Priority priority,@RequestParam(required=false) Category category,@RequestParam(required=false) UUID assignedTo) {
        return tasks.list(jwt,status,priority,category,assignedTo);
    }
    @GetMapping("/report") @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<byte[]> report(@AuthenticationPrincipal Jwt jwt,@RequestParam(required=false) Status status,
    @RequestParam(required=false) Priority priority,@RequestParam(required=false) Category category,@RequestParam(required=false) UUID assignedTo) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=retailflow-tasks.csv")
        .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8")).body(reports.csv(tasks.list(jwt,status,priority,category,assignedTo)));
    }
    @GetMapping("/{id}") public View get(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt) {
        return tasks.get(id,jwt);
    }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public View create(@Valid @RequestBody Write input,@AuthenticationPrincipal Jwt jwt) {
        return tasks.create(input,jwt);
    }
    @PutMapping("/{id}") public View update(@PathVariable UUID id,@Valid @RequestBody Write input,@AuthenticationPrincipal Jwt jwt) {
        return tasks.update(id,input,jwt);
    }
    @PatchMapping("/{id}/status") public View transition(@PathVariable UUID id,@Valid @RequestBody Transition input,@AuthenticationPrincipal Jwt jwt) {
        return tasks.transition(id,input,jwt);
    }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable UUID id,@RequestParam long version,@AuthenticationPrincipal Jwt jwt) {
        tasks.delete(id,version,jwt);
    }
}
