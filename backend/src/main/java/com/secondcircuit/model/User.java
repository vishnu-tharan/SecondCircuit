package com.secondcircuit.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
public class User {

    public enum Role { USER, CENTER_STAFF, ADMIN }

    @Id
    private String id;
    private String name;
    private String email;
    private String passwordHash;
    private String phone;
    private String district;
    private String town;
    private Role role;
    private boolean active;
    private Instant createdAt;
    private Instant updatedAt;

    private User() {
    }

    public User(String id, String name, String email, String passwordHash,
            String phone, String district, String town, Role role) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.phone = phone;
        this.district = district;
        this.town = town;
        this.role = role;
        this.active = true;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getPhone() { return phone; }
    public String getDistrict() { return district; }
    public String getTown() { return town; }
    public Role getRole() { return role; }
    public boolean isActive() { return active; }
}
