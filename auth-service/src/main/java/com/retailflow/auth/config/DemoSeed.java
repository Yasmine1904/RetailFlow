package com.retailflow.auth.config;

import org.springframework.stereotype.Component;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
@Component
public class DemoSeed implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    public DemoSeed(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc=jdbc;
        this.encoder=encoder;
    }
    public void run(ApplicationArguments args) {
        String[][] users = {
            {
                "1","alex","Alex","MANAGER"
            }
            , {
                "2","maria","Maria","EMPLOYEE"
            }
            , {
                "3","andrei","Andrei","EMPLOYEE"
            }
            , {
                "4","elena","Elena","EMPLOYEE"
            }
        };
        for (var u : users) jdbc.update("INSERT INTO users(id,username,display_name,password_hash,role) VALUES (?::uuid,?,?,?,?) ON CONFLICT DO NOTHING",
        "00000000-0000-0000-0000-00000000000"+u[0],u[1],u[2],encoder.encode("Demo123!"),u[3]);
    }
}
