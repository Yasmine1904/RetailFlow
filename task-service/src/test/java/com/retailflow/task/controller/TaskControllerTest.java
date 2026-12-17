package com.retailflow.task.controller;

import com.retailflow.task.config.SecurityConfig;
import com.retailflow.task.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
@WebMvcTest(TaskController.class) @Import(SecurityConfig.class)
class TaskControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean TaskService tasks;
    @MockitoBean ReportService reports;
    @MockitoBean JwtDecoder decoder;
    @Test void securedListRejectsAnonymous()throws Exception {
        mvc.perform(get("/api/tasks")).andExpect(status().isUnauthorized());
    }
    @Test void employeeCannotExport()throws Exception {
        mvc.perform(get("/api/tasks/report").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_EMPLOYEE")))).andExpect(status().isForbidden());
    }
    @Test void invalidTaskFailsValidation()throws Exception {
        mvc.perform(post("/api/tasks").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER"))).contentType("application/json").content("{\"title\":\"\",\"description\":\"\"}")).andExpect(status().isBadRequest());
    }
    @Test void missingOptimisticVersionIsBadRequest()throws Exception {
        mvc.perform(delete("/api/tasks/10000000-0000-0000-0000-000000000001")
            .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER"))))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }
    @Test void unsupportedMethodAndMediaTypeKeepProtocolStatus()throws Exception {
        var manager=jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER"));
        mvc.perform(post("/api/tasks/report").with(manager))
            .andExpect(status().isMethodNotAllowed()).andExpect(jsonPath("$.status").value(405));
        mvc.perform(post("/api/tasks").with(manager).contentType("text/plain").content("invalid"))
            .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.status").value(415));
    }
    @Test void missingRouteKeepsNotFoundStatus()throws Exception {
        mvc.perform(get("/api/tasks/unknown/route").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER"))))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }
}
