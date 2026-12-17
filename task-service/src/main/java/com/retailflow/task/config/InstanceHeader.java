package com.retailflow.task.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.beans.factory.annotation.Value;
@Component
public class InstanceHeader extends OncePerRequestFilter {
    @Value("${INSTANCE_ID:task-local}") String instance;
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
        res.setHeader("X-Instance-Id",instance);
        chain.doFilter(req,res);
    }
}
