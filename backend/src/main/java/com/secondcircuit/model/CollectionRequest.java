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
    public enum Action { SUBMITTED, ACCEPTED, REJECTED, SCHEDULED, RECEIVED, PROCESSING_STARTED, OUTCOMES_RECORDED, COMPLETED, CANCELLED }
    public enum OutcomeType { REUSED, REPAIRED, RECYCLED, TRANSFERRED_FOR_TREATMENT }

    public record Device(String deviceId, String name, DeviceCategory category, String brand, String model,
            Condition condition, int requestedQuantity, @Field(targetType = FieldType.DECIMAL128) BigDecimal estimatedWeightKg,
            String description, String safetyNotes, Integer receivedQuantity,
            @Field(targetType = FieldType.DECIMAL128) BigDecimal measuredWeightKg, String discrepancyNotes,
            List<ProcessingOutcome> processingOutcomes) {

        public Device {
            processingOutcomes = processingOutcomes == null ? List.of() : List.copyOf(processingOutcomes);
        }

        public Device(String deviceId, String name, DeviceCategory category, String brand, String model,
                Condition condition, int requestedQuantity, BigDecimal estimatedWeightKg, String description, String safetyNotes) {
            this(deviceId, name, category, brand, model, condition, requestedQuantity, estimatedWeightKg,
                    description, safetyNotes, null, null, null, List.of());
        }

        public Device withReceipt(int quantity, BigDecimal weight, String discrepancy) {
            return new Device(deviceId, name, category, brand, model, condition, requestedQuantity, estimatedWeightKg,
                    description, safetyNotes, quantity, weight, discrepancy, List.of());
        }

        public Device withOutcomes(List<ProcessingOutcome> outcomes) {
            return new Device(deviceId, name, category, brand, model, condition, requestedQuantity, estimatedWeightKg,
                    description, safetyNotes, receivedQuantity, measuredWeightKg, discrepancyNotes, outcomes);
        }

        public int processedQuantity() {
            return processingOutcomes.stream().mapToInt(ProcessingOutcome::quantity).sum();
        }
    }

    public record ProcessingOutcome(OutcomeType outcomeType, int quantity,
            @Field(targetType = FieldType.DECIMAL128) BigDecimal weightKg, String notes, String processedAt) {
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
    private String scheduledDate;
    private Status status;
    private String notes;
    private String collectionInstructions;
    private String rejectionReason;
    private String cancellationReason;
    private List<Activity> activityHistory;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant receivedAt;
    private Instant completedAt;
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

    public void accept(String actorId, String actorName) {
        recordAction(Action.ACCEPTED, Status.ACCEPTED, actorId, actorName, null);
    }

    public void reject(String actorId, String actorName, String reason) {
        rejectionReason = reason;
        recordAction(Action.REJECTED, Status.REJECTED, actorId, actorName, reason);
    }

    public void schedule(String actorId, String actorName, String date, String instructions) {
        scheduledDate = date;
        collectionInstructions = instructions;
        recordAction(Action.SCHEDULED, Status.SCHEDULED, actorId, actorName, instructions);
    }

    public void cancel(String actorId, String actorName, String reason) {
        cancellationReason = reason;
        recordAction(Action.CANCELLED, Status.CANCELLED, actorId, actorName, reason);
    }

    public void receive(List<Device> receivedDevices, String actorId, String actorName) {
        devices = List.copyOf(receivedDevices);
        recordAction(Action.RECEIVED, Status.RECEIVED, actorId, actorName, null);
        receivedAt = updatedAt;
    }

    public void startProcessing(String actorId, String actorName) {
        recordAction(Action.PROCESSING_STARTED, Status.PROCESSING, actorId, actorName, null);
    }

    public void recordOutcomes(List<Device> processedDevices, String actorId, String actorName) {
        devices = List.copyOf(processedDevices);
        recordAction(Action.OUTCOMES_RECORDED, Status.PROCESSING, actorId, actorName, null);
    }

    public boolean allReceivedDevicesHaveOutcomes() {
        return devices.stream().anyMatch(device -> device.receivedQuantity() != null && device.receivedQuantity() > 0)
                && devices.stream().allMatch(device -> device.receivedQuantity() != null
                        && device.processedQuantity() == device.receivedQuantity());
    }

    public void complete(String actorId, String actorName) {
        recordAction(Action.COMPLETED, Status.COMPLETED, actorId, actorName, null);
        completedAt = updatedAt;
    }

    private void recordAction(Action action, Status nextStatus, String actorId, String actorName, String notes) {
        Status previousStatus = status;
        status = nextStatus;
        updatedAt = Instant.now();
        activityHistory.add(new Activity(action, previousStatus, nextStatus, actorId, actorName, notes, updatedAt));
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
    public String getScheduledDate() { return scheduledDate; }
    public Status getStatus() { return status; }
    public String getNotes() { return notes; }
    public String getCollectionInstructions() { return collectionInstructions; }
    public String getRejectionReason() { return rejectionReason; }
    public String getCancellationReason() { return cancellationReason; }
    public List<Activity> getActivityHistory() { return activityHistory; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Long getVersion() { return version; }
}
