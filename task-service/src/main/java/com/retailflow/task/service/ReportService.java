package com.retailflow.task.service;

import com.retailflow.task.dto.TaskDtos.View;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
@Service
public class ReportService {
    private final RestClient http;
    private final String url;
    public ReportService(RestClient http,@Value("${CSV_FUNCTION_URL:http://nuclio-nuclio-retailflow-csv:8080}") String url) {
        this.http=http;
        this.url=url;
    }
    public byte[] csv(List<View> tasks) {
        try {
            return http.post().uri(url).contentType(MediaType.APPLICATION_JSON).body(Map.of("tasks",tasks)).retrieve().body(byte[].class);
        }
        catch(ResourceAccessException e) {
            boolean timeout=e.getCause() instanceof java.net.http.HttpTimeoutException || e.getCause() instanceof java.net.SocketTimeoutException;
            throw new ResponseStatusException(timeout?HttpStatus.GATEWAY_TIMEOUT:HttpStatus.SERVICE_UNAVAILABLE,"CSV function unavailable");
        }
        catch(RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"CSV function failed");
        }
    }
}
