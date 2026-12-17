package com.retailflow.notification.config;

import java.io.InputStream;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.MediaType;
@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean JwtDecoder jwtDecoder(@Value("${security.public-key}") Resource key) throws Exception {
        RSAPublicKey publicKey;
        try (InputStream in = key.getInputStream()) {
            publicKey = RsaKeyConverters.x509().convert(in);
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey).signatureAlgorithm(SignatureAlgorithm.RS256).build();
        OAuth2TokenValidator<Jwt> claims = jwt -> {
            String role = jwt.getClaimAsString("role");
            boolean subjectValid;
            try { subjectValid = java.util.UUID.fromString(jwt.getSubject()).toString().equalsIgnoreCase(jwt.getSubject()); }
            catch (RuntimeException invalid) { subjectValid = false; }
            boolean valid = jwt.getAudience() != null && jwt.getAudience().contains("retailflow") && jwt.getExpiresAt() != null
            && subjectValid
            && List.of("MANAGER", "EMPLOYEE").contains(role == null ? "" : role)
            && jwt.getClaimAsString("username") != null && !jwt.getClaimAsString("username").isBlank();
            return valid ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(java.time.Duration.ZERO), new JwtIssuerValidator("retailflow-auth"), claims));
        return decoder;
    }
    @Bean JwtAuthenticationConverter jwtConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }
    @Bean SecurityFilterChain security(HttpSecurity http, JwtAuthenticationConverter converter) throws Exception {
        http.csrf(c -> c.disable()).cors(c -> c.disable())
        .sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(c -> c.requestMatchers("/api/auth/login", "/actuator/health", "/ws").permitAll().anyRequest().authenticated())
        .oauth2ResourceServer(c -> c.jwt(j -> j.jwtAuthenticationConverter(converter))
        .authenticationEntryPoint((req,res,e) -> error(res,401,"Unauthorized"))
        .accessDeniedHandler((req,res,e) -> error(res,403,"Forbidden")))
        .exceptionHandling(c -> c.authenticationEntryPoint((req,res,e) -> error(res,401,"Unauthorized"))
        .accessDeniedHandler((req,res,e) -> error(res,403,"Forbidden")));
        return http.build();
    }
    private static void error(jakarta.servlet.http.HttpServletResponse res, int status, String message) throws java.io.IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.getWriter().write("{\"status\":" + status + ",\"message\":\"" + message + "\"}");
    }
}
