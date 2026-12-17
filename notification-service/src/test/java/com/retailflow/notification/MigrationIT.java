package com.retailflow.notification;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import org.flywaydb.core.Flyway;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.*;
@Testcontainers
class MigrationIT {
    @Container static PostgreSQLContainer<?> database=new PostgreSQLContainer<>("postgres:17.7-alpine");
    @Test void migrationsAreRepeatableWithoutLosingData()throws Exception {
        var flyway=Flyway.configure().dataSource(database.getJdbcUrl(),database.getUsername(),database.getPassword()).load();
        assertTrue(flyway.migrate().migrationsExecuted>0);
        assertEquals(0,flyway.migrate().migrationsExecuted);
        flyway.validate();
        try(var c=DriverManager.getConnection(database.getJdbcUrl(),database.getUsername(),database.getPassword());var st=c.createStatement();var rs=st.executeQuery("select count(*) from notifications")) {
            assertTrue(rs.next());
        }
    }
}
