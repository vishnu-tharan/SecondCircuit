package com.secondcircuit.dto;

import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.RecyclingCenter.Service;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;

public final class CenterDtos {

    private CenterDtos() {
    }

    public record ApplicationRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 100) String contactPerson,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = UserDtos.PHONE_PATTERN, message = "Enter a valid phone number") String phone,
            @NotBlank @Size(max = 80) String district,
            @NotBlank @Size(max = 100) String town,
            @NotBlank @Size(max = 240) String address,
            @NotBlank @Size(max = 180) String openingHours,
            @NotBlank @Size(max = 1000) String description,
            @NotEmpty @Size(max = 10) Set<@NotNull DeviceCategory> acceptedCategories,
            @NotEmpty @Size(max = 4) Set<@NotNull Service> services,
            @NotNull Boolean pickupAvailable,
            @NotNull Boolean dropOffAvailable,
            @Size(max = 160) String registrationReference) {

        public ApplicationRequest {
            if (email != null) {
                email = email.strip();
            }
            if (phone != null) {
                phone = phone.strip();
            }
        }
    }

    public record ApplicationStatus(String id, String name, String district, String town,
            RecyclingCenter.VerificationStatus verificationStatus, Instant submittedAt) {

        public static ApplicationStatus from(RecyclingCenter center) {
            return new ApplicationStatus(center.getId(), center.getName(), center.getDistrict(), center.getTown(),
                    center.getVerificationStatus(), center.getCreatedAt());
        }
    }

    public record CategoryOption(DeviceCategory value, String label) {
    }
}
