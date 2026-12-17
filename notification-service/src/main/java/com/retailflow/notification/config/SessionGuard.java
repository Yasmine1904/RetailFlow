package com.retailflow.notification.config;

import java.util.concurrent.*;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.socket.*;
@Component
public class SessionGuard {
    private final Map<String,WebSocketSession> sessions=new ConcurrentHashMap<>();
    private final Map<String,Instant> expiries=new ConcurrentHashMap<>();
    private final Map<String,Instant> opened=new ConcurrentHashMap<>();
    public void opened(WebSocketSession s) {
        sessions.put(s.getId(),s);
        opened.put(s.getId(),Instant.now());
    }
    public void authenticated(String id,Instant expiry) {
        expiries.put(id,expiry);
    }
    public void closed(String id) {
        sessions.remove(id);
        expiries.remove(id);
        opened.remove(id);
    }
    @Scheduled(fixedDelay=1000)
    public void expire() {
        Instant now=Instant.now();
        sessions.forEach((id,s)-> {
            Instant expiry=expiries.getOrDefault(id,opened.getOrDefault(id,now).plusSeconds(10));
            if(!now.isBefore(expiry))try {
                s.close(CloseStatus.POLICY_VIOLATION);
            }
            catch(Exception ignored) {
                closed(id);
            }
        });
    }
}
