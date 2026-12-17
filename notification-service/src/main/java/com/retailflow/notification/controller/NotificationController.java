package com.retailflow.notification.controller;

import com.retailflow.notification.dto.NotificationDtos.View;
import com.retailflow.notification.service.NotificationService;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpStatus;
@RestController @RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService service;
    public NotificationController(NotificationService service) {
        this.service=service;
    }
    @GetMapping public List<View> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(UUID.fromString(jwt.getSubject()));
    }
    @PatchMapping("/{id}/read") public View read(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt) {
        return service.read(id,UUID.fromString(jwt.getSubject()));
    }
    @PatchMapping("/read-all") @ResponseStatus(HttpStatus.NO_CONTENT) public void all(@AuthenticationPrincipal Jwt jwt) {
        service.readAll(UUID.fromString(jwt.getSubject()));
    }
}
