package com.secondcircuit.controller;

import com.secondcircuit.dto.UserDtos;
import com.secondcircuit.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/profile")
    public UserDtos.Profile profile(Authentication authentication) {
        return users.profile(authentication.getName());
    }

    @PutMapping("/profile")
    public UserDtos.Profile updateProfile(Authentication authentication,
            @Valid @RequestBody UserDtos.ProfileUpdate input) {
        return users.updateProfile(authentication.getName(), input);
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(Authentication authentication,
            @Valid @RequestBody UserDtos.PasswordChange input) {
        users.changePassword(authentication.getName(), input);
        return ResponseEntity.noContent().build();
    }
}
