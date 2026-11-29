package com.secondcircuit.model;

import com.secondcircuit.model.RecyclingCenter.CollectionMethod;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Document("collection_requests")
public class CollectionRequest {

    public enum Status { PENDING, ACCEPTED, SCHEDULED, RECEIVED, PROCESSING, COMPLETED, REJECTED, CANCELLED }
    public enum Condition { WORKING, PARTIALLY_WORKING, NOT_WORKING, DAMAGED }
    public enum Action { SUBMITTED, CANCELLED }

    public record Device(String deviceId, String name, DeviceCategory category, String brand, String model,
            Condition condition, int requestedQuantity, @Field(targetType = FieldType.DECIMAL128) BigDecimal estimatedWeightKg,
            String description, String safetyNotes) {
    }

    public record Activity(Action action, Status previousStatus, Status newStatus, String performedBy,
            String performedByName, String notes, Instant timestamp) {
    }

    @Id
    private String id;
    private String requestNumber;
    private String userId;
    private String centerId;
    private String centerName;
    private String submissionKey;
    private String submissionFingerprint;
    private List<Device> devices;
    private CollectionMethod collectionMethod;
    private String collectionAddress;
    private String contactPhone;
    private String preferredDate;
    private Status status;
    private String notes;
    private String cancellationReason;
    private List<Activity> activityHistory;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private Long version;

    private CollectionRequest() {
    }

    public CollectionRequest(String requestNumber, String userId, String userName, RecyclingCenter center,
            String submissionKey, String submissionFingerprint, List<Device> devices, CollectionMethod collectionMethod,
            String collectionAddress, String contactPhone, String preferredDate, String notes) {
        this.requestNumber = requestNumber;
        this.userId = userId;
        this.centerId = center.getId();
        this.centerName = center.getName();
        this.submissionKey = submissionKey;
        this.submissionFingerprint = submissionFingerprint;
        this.devices = List.copyOf(devices);
        this.collectionMethod = collectionMethod;
        this.collectionAddress = collectionAddress;
        this.contactPhone = contactPhone;
        this.preferredDate = preferredDate;
        this.status = Status.PENDING;
        this.notes = notes;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
        this.activityHistory = new ArrayList<>();
        this.activityHistory.add(new Activity(Action.SUBMITTED, null, Status.PENDING, userId, userName, null, createdAt));
    }

    public boolean canCancel() {
        return status == Status.PENDING || status == Status.ACCEPTED;
    }

    public void cancel(String userName, String reason) {
        Status previousStatus = status;
        status = Status.CANCELLED;
        cancellationReason = reason;
        updatedAt = Instant.now();
        activityHistory.add(new Activity(Action.CANCELLED, previousStatus, status, userId, userName, reason, updatedAt));
    }

    public String getId() { return id; }
    public String getRequestNumber() { return requestNumber; }
    public String getCenterId() { return centerId; }
    public String getCenterName() { return centerName; }
    public String getSubmissionFingerprint() { return submissionFingerprint; }
    public List<Device> getDevices() { return devices; }
    public CollectionMethod getCollectionMethod() { return collectionMethod; }
    public String getCollectionAddress() { return collectionAddress; }
    public String getContactPhone() { return contactPhone; }
    public String getPreferredDate() { return preferredDate; }
    public Status getStatus() { return status; }
    public String getNotes() { return notes; }
    public String getCancellationReason() { return cancellationReason; }
    public List<Activity> getActivityHistory() { return activityHistory; }
    public Instant getCreatedAt() { return createdAt; }
}
