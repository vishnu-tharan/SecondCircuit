package com.secondcircuit.dto;

import com.secondcircuit.model.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class UserDtos {

    static final String PHONE_PATTERN = "(?=(?:\\D*\\d){7,15}\\D*$)[+0-9][0-9() -]{6,24}";

    private UserDtos() {
    }

    public record Registration(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = PHONE_PATTERN, message = "Enter a valid phone number") String phone,
            @NotBlank @Size(max = 80) String district,
            @NotBlank @Size(max = 100) String town,
            @NotBlank @Size(min = 10, max = 72) String password,
            @NotBlank @Size(max = 72) String confirmPassword) {

        public Registration {
            if (email != null) {
                email = email.strip();
            }
            if (phone != null) {
                phone = phone.strip();
            }
        }
    }

    public record ProfileUpdate(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Pattern(regexp = PHONE_PATTERN, message = "Enter a valid phone number") String phone,
            @NotBlank @Size(max = 80) String district,
            @NotBlank @Size(max = 100) String town) {

        public ProfileUpdate {
            if (phone != null) {
                phone = phone.strip();
            }
        }
    }

    public record PasswordChange(
            @NotBlank @Size(max = 72) String currentPassword,
            @NotBlank @Size(min = 10, max = 72) String newPassword,
            @NotBlank @Size(max = 72) String confirmPassword) {
    }

    public record Profile(String id, String name, String email, String phone, String district,
            String town, User.Role role) {

        public static Profile from(User user) {
            return from(user, user.getRole());
        }

        public static Profile from(User user, User.Role role) {
            return new Profile(user.getId(), user.getName(), user.getEmail(), user.getPhone(),
                    user.getDistrict(), user.getTown(), role);
        }
    }

    public record AccountStatus(@NotNull Boolean active) {
    }

    public record AccountSummary(String id, String name, String email, User.Role role, boolean active) {
    }
}
