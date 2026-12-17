package com.retailflow.notification.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.messaging.*;
import org.springframework.messaging.support.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.simp.config.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.*;
import org.springframework.web.socket.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
@Configuration @EnableWebSocketMessageBroker @EnableScheduling
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final JwtDecoder decoder;
    private final JwtAuthenticationConverter converter;
    private final SessionGuard sessions;
    public WebSocketConfig(JwtDecoder decoder,JwtAuthenticationConverter converter,SessionGuard sessions) {
        this.decoder=decoder;
        this.converter=converter;
        this.sessions=sessions;
    }
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins("http://localhost:8080");
    }
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue").setHeartbeatValue(new long[] {
            10000,10000
        }
        ).setTaskScheduler(heartbeatScheduler());
        registry.setUserDestinationPrefix("/user");
        registry.setApplicationDestinationPrefixes("/app");
    }
    @org.springframework.context.annotation.Bean
    public org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler heartbeatScheduler() {
        var scheduler=new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("stomp-heartbeat-");
        return scheduler;
    }
    public void configureClientInboundChannel(ChannelRegistration channel) {
        channel.interceptors(new ChannelInterceptor() {
            public Message<?> preSend(Message<?> message,MessageChannel channel) {
                StompHeaderAccessor h=MessageHeaderAccessor.getAccessor(message,StompHeaderAccessor.class);
                if(h==null)throw new AccessDeniedException("STOMP required");
                var command=h.getCommand();
                if(command==StompCommand.CONNECT) {
                    String bearer=h.getFirstNativeHeader("Authorization");
                    if(bearer==null || !bearer.startsWith("Bearer "))throw new AccessDeniedException("Bearer token required");
                    Jwt jwt=decoder.decode(bearer.substring(7));
                    if(!Instant.now().isBefore(jwt.getExpiresAt()))throw new AccessDeniedException("Token expired");
                    h.setUser(converter.convert(jwt));h.getSessionAttributes().put("expires",jwt.getExpiresAt());sessions.authenticated(h.getSessionId(),jwt.getExpiresAt());return message;
                }
                if(h.getUser()==null || h.getSessionAttributes()==null || !(h.getSessionAttributes().get("expires") instanceof Instant expiry) || !Instant.now().isBefore(expiry))throw new AccessDeniedException("Authentication expired");
                if(command==StompCommand.SUBSCRIBE && !"/user/queue/notifications".equals(h.getDestination()))throw new AccessDeniedException("Personal inbox only");
                if(command!=null && command!=StompCommand.SUBSCRIBE && command!=StompCommand.UNSUBSCRIBE && command!=StompCommand.DISCONNECT)throw new AccessDeniedException("Client sends forbidden");
                return message;
            }
        });
    }
    public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
        registry.setMessageSizeLimit(8192).setSendBufferSizeLimit(32768).setSendTimeLimit(5000);
        registry.addDecoratorFactory(handler->new WebSocketHandlerDecorator(handler) {
            public void afterConnectionEstablished(WebSocketSession session)throws Exception {
                sessions.opened(session);super.afterConnectionEstablished(session);
            }
            public void afterConnectionClosed(WebSocketSession session,CloseStatus status)throws Exception {
                sessions.closed(session.getId());super.afterConnectionClosed(session,status);
            }
        });
    }
}
