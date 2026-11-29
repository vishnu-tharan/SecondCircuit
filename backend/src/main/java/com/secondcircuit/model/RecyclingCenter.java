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

    public enum CollectionMethod { PICKUP, DROP_OFF }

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
    private String verificationNotes;
    private String verifiedBy;
    private Instant verifiedAt;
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
    public String getContactPerson() { return contactPerson; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getDistrict() { return district; }
    public String getTown() { return town; }
    public String getAddress() { return address; }
    public String getOpeningHours() { return openingHours; }
    public String getDescription() { return description; }
    public Set<DeviceCategory> getAcceptedCategories() { return acceptedCategories; }
    public Set<Service> getServices() { return services; }
    public boolean isPickupAvailable() { return pickupAvailable; }
    public boolean isDropOffAvailable() { return dropOffAvailable; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public String getRegistrationReference() { return registrationReference; }
    public String getVerificationNotes() { return verificationNotes; }
    public String getVerifiedBy() { return verifiedBy; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean isInApproval() {
        return verificationStatus == VerificationStatus.APPROVED && !active;
    }

    public boolean allowsOperatorAccess() {
        return verificationStatus == VerificationStatus.SUSPENDED
                || (verificationStatus == VerificationStatus.APPROVED && active);
    }

    public void recordDecision(VerificationStatus status, String reviewerId, String notes) {
        verificationStatus = status;
        verificationNotes = notes;
        verifiedBy = reviewerId;
        verifiedAt = Instant.now();
        updatedAt = verifiedAt;
        active = false;
    }

    public void activate() {
        active = true;
        updatedAt = Instant.now();
    }

    public void updateContact(String contactPerson, String email, String phone, String openingHours) {
        this.contactPerson = contactPerson;
        this.email = email;
        this.phone = phone;
        this.openingHours = openingHours;
        updatedAt = Instant.now();
    }

    public void resubmit(String name, String contactPerson, String email, String phone, String district, String town,
            String address, String openingHours, String description, Set<DeviceCategory> acceptedCategories,
            Set<Service> services, boolean pickupAvailable, boolean dropOffAvailable, String registrationReference) {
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
        this.verificationNotes = null;
        this.verifiedBy = null;
        this.verifiedAt = null;
        this.active = false;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }
}
