package com.secondcircuit.dto;

import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.CollectionRequest.Condition;
import com.secondcircuit.model.CollectionRequest.OutcomeType;
import com.secondcircuit.model.CollectionRequest.Status;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter.CollectionMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class RequestDtos {

    public enum StaffAction { ACCEPT, REJECT, SCHEDULE, CANCEL, RECEIVE, START_PROCESSING, RECORD_OUTCOMES, COMPLETE }

    private RequestDtos() {
    }

    public record DeviceInput(@NotBlank @Size(max = 120) String name, @NotNull DeviceCategory category,
            @Size(max = 80) String brand, @Size(max = 80) String model, @NotNull Condition condition,
            @NotNull @Min(1) @Max(1000) Integer quantity,
            @DecimalMin("0.001") @DecimalMax("99999.999") @Digits(integer = 5, fraction = 3) BigDecimal estimatedWeightKg,
            @Size(max = 500) String description, @Size(max = 500) String safetyNotes) {

        public DeviceInput {
            name = clean(name);
            brand = clean(brand);
            model = clean(model);
            description = clean(description);
            safetyNotes = clean(safetyNotes);
            estimatedWeightKg = normalizeWeight(estimatedWeightKg);
        }

        public CollectionRequest.Device toDevice() {
            return new CollectionRequest.Device(UUID.randomUUID().toString(), name, category, brand, model, condition,
                    quantity, estimatedWeightKg, description, safetyNotes);
        }
    }

    public record Create(@NotBlank @Size(max = 64) String centerId,
            @NotEmpty @Size(max = 20) List<@NotNull @Valid DeviceInput> devices,
            @NotNull CollectionMethod collectionMethod, @NotNull LocalDate preferredDate,
            @Size(max = 240) String collectionAddress,
            @Pattern(regexp = UserDtos.PHONE_PATTERN, message = "Enter a valid pickup phone number") String contactPhone,
            @Size(max = 500) String notes) {

        public Create {
            centerId = clean(centerId);
            collectionAddress = collectionMethod == CollectionMethod.DROP_OFF ? null : clean(collectionAddress);
            contactPhone = collectionMethod == CollectionMethod.DROP_OFF ? null : clean(contactPhone);
            notes = collectionMethod == CollectionMethod.DROP_OFF ? null : clean(notes);
        }
    }

    public record Cancellation(@Size(max = 500) String reason) {
        public Cancellation {
            reason = clean(reason);
        }
    }

    public record Rejection(@NotBlank @Size(max = 500) String reason) {
        public Rejection {
            reason = clean(reason);
        }
    }

    public record Schedule(@NotNull LocalDate scheduledDate, @Size(max = 500) String instructions) {
        public Schedule {
            instructions = clean(instructions);
        }
    }

    public record Receipt(@NotEmpty @Size(max = 20) List<@NotNull @Valid ReceivedDevice> devices) {
    }

    public record ReceivedDevice(@NotBlank @Size(max = 64) String deviceId,
            @NotNull @Min(0) @Max(1000) Integer quantity,
            @NotNull @DecimalMin("0") @DecimalMax("99999.999") @Digits(integer = 5, fraction = 3) BigDecimal weightKg,
            @Size(max = 500) String discrepancyNotes) {
        public ReceivedDevice {
            weightKg = normalizeWeight(weightKg);
            discrepancyNotes = clean(discrepancyNotes);
        }
    }

    public record OutcomesUpdate(@NotNull @PositiveOrZero Long version,
            @NotEmpty @Size(max = 20) List<@NotNull @Valid DeviceOutcomes> devices) {
    }

    public record DeviceOutcomes(@NotBlank @Size(max = 64) String deviceId,
            @NotNull @Size(max = 20) List<@NotNull @Valid OutcomeInput> outcomes) {
    }

    public record OutcomeInput(@NotNull OutcomeType outcomeType, @NotNull @Min(1) @Max(1000) Integer quantity,
            @NotNull @DecimalMin("0") @DecimalMax("99999.999") @Digits(integer = 5, fraction = 3) BigDecimal weightKg,
            @Size(max = 500) String notes, @NotNull LocalDate processedAt) {
        public OutcomeInput {
            weightKg = normalizeWeight(weightKg);
            notes = clean(notes);
        }

        public CollectionRequest.ProcessingOutcome toOutcome() {
            return new CollectionRequest.ProcessingOutcome(outcomeType, quantity, weightKg, notes, processedAt.toString());
        }
    }

    public record Summary(String id, String requestNumber, String centerName, CollectionMethod collectionMethod,
            String preferredDate, String scheduledDate, Status status, Instant createdAt) {
        public static Summary from(CollectionRequest request) {
            return new Summary(request.getId(), request.getRequestNumber(), request.getCenterName(), request.getCollectionMethod(),
                    request.getPreferredDate(), request.getScheduledDate(), request.getStatus(), request.getCreatedAt());
        }
    }

    public record Details(Summary summary, String centerId, List<CollectionRequest.Device> devices,
            String collectionAddress, String contactPhone, String notes, String collectionInstructions,
            String rejectionReason, String cancellationReason, List<CollectionRequest.Activity> activityHistory,
            boolean canCancel, boolean assignedToCenter, List<StaffAction> staffActions, String centerPhone,
            Instant receivedAt, Instant completedAt, Long version) {
        public static Details from(CollectionRequest request) {
            return from(request, false, List.of(), null);
        }

        public static Details from(CollectionRequest request, boolean assignedToCenter, List<StaffAction> staffActions,
                String centerPhone) {
            return new Details(Summary.from(request), request.getCenterId(), request.getDevices(), request.getCollectionAddress(),
                    request.getContactPhone(), request.getNotes(), request.getCollectionInstructions(), request.getRejectionReason(),
                    request.getCancellationReason(), request.getActivityHistory(), !assignedToCenter && request.canCancel(),
                    assignedToCenter, staffActions, centerPhone, request.getReceivedAt(), request.getCompletedAt(), request.getVersion());
        }
    }

    public record RequestPage(List<Summary> items, int page, int totalPages) {
    }

    public record Filters(String search, Status status, LocalDate from, LocalDate to) {
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static BigDecimal normalizeWeight(BigDecimal weight) {
        return weight == null ? null : weight.stripTrailingZeros();
    }
}
