package com.retailflow.activity.controller;

import com.retailflow.activity.service.ActivityService;
import com.retailflow.activity.dto.ActivityDtos.View;
import java.time.Instant;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
@RestController @RequestMapping("/api/activity") @PreAuthorize("hasRole('MANAGER')")
public class ActivityController {
    private final ActivityService service;
    public ActivityController(ActivityService service) {
        this.service=service;
    }
    @GetMapping public List<View> list(@RequestParam(required=false) UUID taskId,@RequestParam(required=false) String type,
    @RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to) {
        return service.list(taskId,type,from,to);
    }
}
