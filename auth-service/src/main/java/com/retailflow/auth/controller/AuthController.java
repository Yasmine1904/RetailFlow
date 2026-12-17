package com.retailflow.auth.controller;

import com.retailflow.auth.service.AuthService;
import com.retailflow.auth.dto.AuthDtos.*;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
@RestController
public class AuthController {
    private final AuthService service;
    public AuthController(AuthService service) {
        this.service=service;
    }
    @PostMapping("/api/auth/login") public Token login(@Valid @RequestBody Login login) {
        return service.login(login);
    }
    @GetMapping("/api/employees") @PreAuthorize("hasRole('MANAGER')") public List<Employee> employees() {
        return service.employees();
    }
    @GetMapping("/api/employees/{id}") @PreAuthorize("hasRole('MANAGER')") public Employee employee(@PathVariable UUID id) {
        return service.employee(id);
    }
}
