package com.retailflow.task.service;

import com.retailflow.task.dto.TaskDtos.Employee;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Service
public class EmployeeClient {
    private final RestClient http;
    private final String url;
    public EmployeeClient(RestClient http,@Value("${AUTH_URL:http://auth-service:8080}") String url) {
        this.http=http;
        this.url=url;
    }
    public Employee resolve(UUID id,String token) {
        if(id==null) return null;
        try {
            return http.get().uri(url+"/api/employees/"+id).headers(h -> h.setBearerAuth(token)).retrieve().body(Employee.class);
        }
        catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Assignee must be an existing employee");
        }
        catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Employee validation unavailable");
        }
    }
}
