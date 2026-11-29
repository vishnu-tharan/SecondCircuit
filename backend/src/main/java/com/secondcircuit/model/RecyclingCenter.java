package com.secondcircuit.model;

import java.time.Instant;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("recycling_centers")
public class RecyclingCenter {

    public enum VerificationStatus { PENDING, APPROVED, REJECTED, SUSPENDED }

    public enum Service { REPAIR, REUSE, RECYCLING, TRANSFER_FOR_TREATMENT }

    @Id
    private String id;
    private String ownerId;
    private String name;
    private String contactPerson;
    private String email;
    private String phone;
    private String district;
    private String town;
    private String address;
    private String openingHours;
    private String description;
    private Set<DeviceCategory> acceptedCategories;
    private Set<Service> services;
    private boolean pickupAvailable;
    private boolean dropOffAvailable;
    private String registrationReference;
    private VerificationStatus verificationStatus;
    private boolean active;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private Long version;

    private RecyclingCenter() {
    }

    public RecyclingCenter(String ownerId, String name, String contactPerson, String email, String phone,
            String district, String town, String address, String openingHours, String description,
            Set<DeviceCategory> acceptedCategories, Set<Service> services, boolean pickupAvailable,
            boolean dropOffAvailable, String registrationReference) {
        this.ownerId = ownerId;
        this.name = name;
        this.contactPerson = contactPerson;
        this.email = email;
        this.phone = phone;
        this.district = district;
        this.town = town;
        this.address = address;
        this.openingHours = openingHours;
        this.description = description;
        this.acceptedCategories = Set.copyOf(acceptedCategories);
        this.services = Set.copyOf(services);
        this.pickupAvailable = pickupAvailable;
        this.dropOffAvailable = dropOffAvailable;
        this.registrationReference = registrationReference;
        this.verificationStatus = VerificationStatus.PENDING;
        this.active = false;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public String getId() { return id; }
    public String getOwnerId() { return ownerId; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getDistrict() { return district; }
    public String getTown() { return town; }
    public Set<DeviceCategory> getAcceptedCategories() { return acceptedCategories; }
    public Set<Service> getServices() { return services; }
    public boolean isPickupAvailable() { return pickupAvailable; }
    public boolean isDropOffAvailable() { return dropOffAvailable; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
