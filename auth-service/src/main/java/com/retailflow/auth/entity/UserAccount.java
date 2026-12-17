package com.retailflow.auth.entity;

import jakarta.persistence.*;
import java.util.UUID;
@Entity @Table(name="users")
public class UserAccount {
    @Id public UUID id;
    @Column(nullable=false, unique=true) public String username;
    @Column(nullable=false) public String displayName;
    @Column(nullable=false) public String passwordHash;
    @Column(nullable=false) public String role;
    protected UserAccount() {
    }
}
