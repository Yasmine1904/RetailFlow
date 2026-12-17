package com.retailflow.auth.mapper;

import com.retailflow.auth.dto.AuthDtos.Employee;
import com.retailflow.auth.entity.UserAccount;
public final class UserMapper {
    private UserMapper() {
    }
    public static Employee employee(UserAccount u) {
        return new Employee(u.id,u.username,u.displayName);
    }
}
