package com.retailflow.auth.repository;

import com.retailflow.auth.entity.UserAccount;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface UserRepository extends JpaRepository<UserAccount,UUID> {
    Optional<UserAccount> findByUsername(String username);
    List<UserAccount> findByRoleOrderByDisplayName(String role);
}
