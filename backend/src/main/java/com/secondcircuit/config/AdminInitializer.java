package com.secondcircuit.config;

import com.secondcircuit.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminInitializer implements ApplicationRunner {

    private final UserService users;
    private final String email;
    private final String password;

    public AdminInitializer(UserService users, @Value("${ADMIN_EMAIL:}") String email,
            @Value("${ADMIN_PASSWORD:}") String password) {
        this.users = users;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() && password.isEmpty()) {
            return;
        }
        if (email.isBlank() || password.isEmpty()) {
            throw new IllegalStateException("Set both ADMIN_EMAIL and ADMIN_PASSWORD to create an administrator.");
        }
        users.initializeAdmin(email, password);
    }
}
