package com.retailflow.auth.service;

import com.retailflow.auth.repository.UserRepository;
import com.retailflow.auth.dto.AuthDtos.*;
import com.retailflow.auth.mapper.UserMapper;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final String dummy;
    public AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder encoder) {
        this.users=users;
        this.passwords=passwords;
        this.encoder=encoder;
        this.dummy=passwords.encode("invalid-user-timing");
    }
    public Token login(Login login) {
        var user = users.findByUsername(login.username());
        boolean matches = passwords.matches(login.password(),user.map(u -> u.passwordHash).orElse(dummy));
        if (user.isEmpty() || !matches) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials");
        var u = user.get();
        var now = Instant.now();
        var expires = now.plusSeconds(3600);
        var claims = JwtClaimsSet.builder().issuer("retailflow-auth").audience(List.of("retailflow"))
        .subject(u.id.toString()).issuedAt(now).expiresAt(expires).claim("username",u.username).claim("role",u.role).build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(),claims)).getTokenValue();
        return new Token(token,expires.getEpochSecond(),u.id,u.username,u.displayName,u.role);
    }
    public List<Employee> employees() {
        return users.findByRoleOrderByDisplayName("EMPLOYEE").stream().map(UserMapper::employee).toList();
    }
    public Employee employee(UUID id) {
        return users.findById(id).filter(u -> u.role.equals("EMPLOYEE")).map(UserMapper::employee)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Employee not found"));
    }
}
