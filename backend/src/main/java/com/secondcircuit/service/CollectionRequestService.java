package com.secondcircuit.service;

import com.secondcircuit.dto.RequestDtos;
import com.secondcircuit.dto.RequestDtos.StaffAction;
import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.CollectionRequest.Device;
import com.secondcircuit.model.CollectionRequest.ProcessingOutcome;
import com.secondcircuit.model.CollectionRequest.Status;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.RecyclingCenter.CollectionMethod;
import com.secondcircuit.repository.CollectionRequestRepository;
import com.secondcircuit.repository.RecyclingCenterRepository;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class CollectionRequestService {

    private static final ZoneId COLLECTION_ZONE = ZoneId.of("Asia/Colombo");
    private static final int PAGE_SIZE = 12;
    private static final int REFERENCE_ATTEMPTS = 5;
    private final CollectionRequestRepository requests;
    private final RecyclingCenterRepository centers;
    private final UserService users;
    private final MongoTemplate mongo;
    private final JsonMapper json;
    private boolean indexesReady;

    public CollectionRequestService(CollectionRequestRepository requests, RecyclingCenterRepository centers,
            UserService users, MongoTemplate mongo, JsonMapper json) {
        this.requests = requests;
        this.centers = centers;
        this.users = users;
        this.mongo = mongo;
        this.json = json;
    }

    public record Submission(RequestDtos.Details request, boolean created) {
    }

    public Submission create(String userId, UUID submissionKey, RequestDtos.Create input) {
        String key = submissionKey.toString();
        String fingerprint = fingerprint(input);
        var existing = requests.findByUserIdAndSubmissionKey(userId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        LocalDate today = LocalDate.now(COLLECTION_ZONE);
        if (input.preferredDate().isBefore(today)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose today or a future date.");
        }
        String userName = users.profile(userId).name();
        var devices = input.devices().stream().map(RequestDtos.DeviceInput::toDevice).toList();
        ensureIndexes();
        for (int attempt = 0; attempt < REFERENCE_ATTEMPTS; attempt++) {
            RecyclingCenter center = collectionCenter(input);
            String reference = String.format(Locale.ROOT, "SC-%d-%06d", today.getYear(),
                    ThreadLocalRandom.current().nextInt(100_000, 1_000_000));
            var request = new CollectionRequest(reference, userId, userName, center, key, fingerprint, devices,
                    input.collectionMethod(), input.collectionAddress(), input.contactPhone(), input.preferredDate().toString(), input.notes());
            try {
                return new Submission(RequestDtos.Details.from(requests.insert(request)), true);
            } catch (DuplicateKeyException exception) {
                existing = requests.findByUserIdAndSubmissionKey(userId, key);
                if (existing.isPresent()) {
                    return replay(existing.get(), fingerprint);
                }
            }
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Could not assign a request reference. Try again.");
    }

    public RequestDtos.RequestPage list(String userId, int page, RequestDtos.Filters filters) {
        return search(page, filters, Criteria.where("userId").is(userId));
    }

    public RequestDtos.RequestPage listAssigned(String operatorId, int page, RequestDtos.Filters filters) {
        RecyclingCenter center = operatorCenter(operatorId);
        return search(page, filters, Criteria.where("centerId").is(center.getId()));
    }

    public RequestDtos.RequestPage listForReview(int page, RequestDtos.Filters filters) {
        return search(page, filters, null);
    }

    private RequestDtos.RequestPage search(int page, RequestDtos.Filters filters, Criteria scope) {
        PageRequest paging = requestPage(page);
        String search = filters.search().strip();
        if (search.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Search using 100 characters or fewer.");
        }
        if (outsideCalendar(filters.from()) || outsideCalendar(filters.to())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose dates with a four-digit year.");
        }
        if (filters.from() != null && filters.to() != null && filters.from().isAfter(filters.to())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The end date must be on or after the start date.");
        }

        var query = new Query();
        if (scope != null) query.addCriteria(scope);
        if (filters.status() != null) query.addCriteria(Criteria.where("status").is(filters.status()));
        if (!search.isEmpty()) {
            Pattern text = Pattern.compile(Pattern.quote(search), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            query.addCriteria(new Criteria().orOperator(Criteria.where("requestNumber").regex(text),
                    Criteria.where("centerName").regex(text)));
        }
        if (filters.from() != null || filters.to() != null) {
            Criteria submitted = Criteria.where("createdAt");
            if (filters.from() != null) submitted.gte(filters.from().atStartOfDay(COLLECTION_ZONE).toInstant());
            if (filters.to() != null) submitted.lt(filters.to().plusDays(1).atStartOfDay(COLLECTION_ZONE).toInstant());
            query.addCriteria(submitted);
        }

        long total = mongo.count(query, CollectionRequest.class);
        var records = mongo.find(Query.of(query).with(paging), CollectionRequest.class);
        var results = new PageImpl<>(records, paging, total).map(RequestDtos.Summary::from);
        return new RequestDtos.RequestPage(results.getContent(), results.getNumber(), results.getTotalPages());
    }

    private static boolean outsideCalendar(LocalDate date) {
        return date != null && (date.getYear() < 1 || date.getYear() > 9999);
    }

    private static PageRequest requestPage(int page) {
        if (page < 0 || page > Integer.MAX_VALUE / PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid page.");
        }
        return PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    public RequestDtos.Details reviewDetails(String id) {
        var request = requests.findById(id).orElseThrow(CollectionRequestService::requestNotFound);
        var history = request.getActivityHistory().stream()
                .map(entry -> entry.action() == CollectionRequest.Action.SCHEDULED
                        ? new CollectionRequest.Activity(entry.action(), entry.previousStatus(), entry.newStatus(),
                                entry.performedBy(), entry.performedByName(), null, entry.timestamp())
                        : entry)
                .toList();
        return new RequestDtos.Details(RequestDtos.Summary.from(request), request.getCenterId(), request.getDevices(),
                null, null, null, null, request.getRejectionReason(), request.getCancellationReason(),
                history, false, false, List.of(), null, request.getReceivedAt(),
                request.getCompletedAt(), request.getVersion());
    }

    public RequestDtos.Details details(String userId, String id, boolean centerStaff) {
        var owned = requests.findByIdAndUserId(id, userId);
        if (owned.isPresent()) {
            CollectionRequest request = owned.get();
            String phone = request.getStatus() == Status.SCHEDULED
                    ? centers.findById(request.getCenterId()).map(RecyclingCenter::getPhone).orElse(null) : null;
            return RequestDtos.Details.from(request, false, List.of(), phone);
        }
        if (!centerStaff) throw requestNotFound();
        RecyclingCenter center = operatorCenter(userId);
        return assignedDetails(assignedRequest(center, id), center);
    }

    public RequestDtos.Details accept(String operatorId, String id) {
        RecyclingCenter center = operatorCenter(operatorId);
        CollectionRequest request = assignedRequest(center, id);
        requireActiveCenter(center);
        requireStatus(request, Status.PENDING, "Only pending requests can be accepted.");
        request.accept(operatorId, users.profile(operatorId).name());
        return assignedDetails(requests.save(request), center);
    }

    public RequestDtos.Details reject(String operatorId, String id, RequestDtos.Rejection input) {
        RecyclingCenter center = operatorCenter(operatorId);
        CollectionRequest request = assignedRequest(center, id);
        requireStatus(request, Status.PENDING, "Only pending requests can be rejected.");
        request.reject(operatorId, users.profile(operatorId).name(), input.reason());
        return assignedDetails(requests.save(request), center);
    }

    public RequestDtos.Details schedule(String operatorId, String id, RequestDtos.Schedule input) {
        RecyclingCenter center = operatorCenter(operatorId);
        CollectionRequest request = assignedRequest(center, id);
        requireActiveCenter(center);
        requireStatus(request, Status.ACCEPTED, "Accept the request before scheduling it.");
        requireMethod(center, request.getCollectionMethod());
        if (input.scheduledDate().isBefore(LocalDate.now(COLLECTION_ZONE))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose today or a future date for the collection.");
        }
        request.schedule(operatorId, users.profile(operatorId).name(), input.scheduledDate().toString(), input.instructions());
        return assignedDetails(requests.save(request), center);
    }

    public RequestDtos.Details receive(String operatorId, String id, RequestDtos.Receipt input) {
        RecyclingCenter center = operatorCenter(operatorId);
        CollectionRequest request = assignedRequest(center, id);
        requireStatus(request, Status.SCHEDULED, "Only scheduled requests can be marked as received.");

        Map<String, RequestDtos.ReceivedDevice> entries = deviceEntries(request.getDevices(), input.devices(), RequestDtos.ReceivedDevice::deviceId);
        List<Device> received = request.getDevices().stream().map(device -> recordReceipt(device, entries.get(device.deviceId()))).toList();
        if (received.stream().noneMatch(device -> device.receivedQuantity() > 0)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Record at least one received device to confirm this handover.");
        }
        request.receive(received, operatorId, users.profile(operatorId).name());
        return assignedDetails(requests.save(request), center);
    }

    public RequestDtos.Details startProcessing(String operatorId, String id) {
        RecyclingCenter center = operatorCenter(operatorId);
        CollectionRequest request = assignedRequest(center, id);
        requireStatus(request, Status.RECEIVED, "Confirm device receipt before starting processing.");
        request.startProcessing(operatorId, users.profile(operatorId).name());
        return assignedDetails(requests.save(request), center);
    }

    public RequestDtos.Details saveOutcomes(String operatorId, String id, RequestDtos.OutcomesUpdate input) {
        RecyclingCenter center = operatorCenter(operatorId);
        CollectionRequest request = assignedRequest(center, id);
        requireStatus(request, Status.PROCESSING, "Outcomes can be recorded while this request is processing.");

        List<Device> received = request.getDevices().stream().filter(device -> device.receivedQuantity() > 0).toList();
        Map<String, RequestDtos.DeviceOutcomes> entries = deviceEntries(received, input.devices(), RequestDtos.DeviceOutcomes::deviceId);
        LocalDate receiptDate = request.getReceivedAt().atZone(COLLECTION_ZONE).toLocalDate();
        LocalDate today = LocalDate.now(COLLECTION_ZONE);
        List<Device> updated = request.getDevices().stream().map(device -> {
            if (device.receivedQuantity() == 0) return device;
            var outcomes = entries.get(device.deviceId()).outcomes();
            return recordDeviceOutcomes(device, outcomes, receiptDate, today);
        }).toList();

        if (updated.equals(request.getDevices())) return assignedDetails(request, center);
        if (!Objects.equals(input.version(), request.getVersion())) {
            throw new ApiException(HttpStatus.CONFLICT, "The outcomes changed since you opened this request. Refresh and try again.");
        }
        request.recordOutcomes(updated, operatorId, users.profile(operatorId).name());
        return assignedDetails(requests.save(request), center);
    }

    public RequestDtos.Details complete(String operatorId, String id) {
        RecyclingCenter center = operatorCenter(operatorId);
        CollectionRequest request = assignedRequest(center, id);
        requireStatus(request, Status.PROCESSING, "Only a processing request can be completed.");
        if (!request.allReceivedDevicesHaveOutcomes()) {
            throw new ApiException(HttpStatus.CONFLICT, "Record an outcome for every received item before completing the request.");
        }
        request.complete(operatorId, users.profile(operatorId).name());
        return assignedDetails(requests.save(request), center);
    }

    private static <T> Map<String, T> deviceEntries(List<Device> devices, List<T> entries, Function<T, String> deviceId) {
        Map<String, T> byId = new HashMap<>();
        for (T entry : entries) {
            if (byId.putIfAbsent(deviceId.apply(entry), entry) != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Include only one record per device entry.");
            }
        }
        if (byId.size() != devices.size() || devices.stream().anyMatch(device -> !byId.containsKey(device.deviceId()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Include a record for each device entry shown for this action.");
        }
        return byId;
    }

    private static Device recordReceipt(Device device, RequestDtos.ReceivedDevice received) {
        if (received.quantity() != device.requestedQuantity() && received.discrepancyNotes() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Explain the difference in quantity for " + device.name() + ".");
        }
        if (received.quantity() == 0 && received.weightKg().signum() != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use zero measured weight for items that were not received.");
        }
        if (received.quantity() > 0 && received.weightKg().signum() == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a measured weight greater than zero for " + device.name() + ".");
        }
        return device.withReceipt(received.quantity(), received.weightKg(), received.discrepancyNotes());
    }

    private static Device recordDeviceOutcomes(Device device, List<RequestDtos.OutcomeInput> inputs,
            LocalDate receiptDate, LocalDate today) {
        if (inputs.stream().anyMatch(outcome -> outcome.processedAt().isBefore(receiptDate) || outcome.processedAt().isAfter(today))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use processing dates between the receipt date and today.");
        }
        List<ProcessingOutcome> outcomes = inputs.stream().map(RequestDtos.OutcomeInput::toOutcome).toList();
        int quantity = outcomes.stream().mapToInt(ProcessingOutcome::quantity).sum();
        if (quantity > device.receivedQuantity()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Outcome quantities exceed the received quantity for " + device.name() + ".");
        }
        BigDecimal weight = outcomes.stream().map(ProcessingOutcome::weightKg).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (weight.compareTo(device.measuredWeightKg()) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Outcome weights exceed the measured weight for " + device.name() + ".");
        }
        return device.withOutcomes(outcomes);
    }

    public RequestDtos.Details cancel(String userId, String id, RequestDtos.Cancellation input, boolean centerStaff) {
        var owned = requests.findByIdAndUserId(id, userId);
        if (owned.isPresent()) return cancelOwned(userId, owned.get(), input.reason());
        if (!centerStaff) throw requestNotFound();

        RecyclingCenter center = operatorCenter(userId);
        CollectionRequest request = assignedRequest(center, id);
        if (request.getStatus() == Status.CANCELLED) {
            return assignedDetails(request, center);
        }
        boolean canStaffCancel = request.getStatus() == Status.SCHEDULED
                || (request.getStatus() == Status.ACCEPTED && !center.isActive());
        if (!canStaffCancel) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Center staff can cancel a scheduled request after coordinating with the user.");
        }
        if (input.reason() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the reason for cancelling this request.");
        }
        request.cancel(userId, users.profile(userId).name(), input.reason());
        return assignedDetails(requests.save(request), center);
    }

    private RequestDtos.Details cancelOwned(String userId, CollectionRequest request, String reason) {
        if (request.getStatus() == Status.CANCELLED) return RequestDtos.Details.from(request);
        if (request.getStatus() == Status.SCHEDULED) {
            throw new ApiException(HttpStatus.CONFLICT, "Contact the center to coordinate cancellation of this scheduled request.");
        }
        if (!request.canCancel()) {
            throw new ApiException(HttpStatus.CONFLICT, "Only pending or accepted requests can be cancelled here.");
        }
        request.cancel(userId, users.profile(userId).name(), reason);
        return RequestDtos.Details.from(requests.save(request));
    }

    private RecyclingCenter collectionCenter(RequestDtos.Create input) {
        RecyclingCenter center = centers.findById(input.centerId())
                .filter(value -> value.isActive() && value.getVerificationStatus() == RecyclingCenter.VerificationStatus.APPROVED)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Choose an active approved recycling center."));
        requireMethod(center, input.collectionMethod());
        if (input.collectionMethod() == CollectionMethod.PICKUP && (input.collectionAddress() == null || input.contactPhone() == null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a pickup address and contact phone number.");
        }
        if (input.devices().stream().anyMatch(device -> !center.getAcceptedCategories().contains(device.category()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose device categories accepted by this center.");
        }
        return center;
    }

    private RecyclingCenter operatorCenter(String operatorId) {
        return centers.findByOwnerId(operatorId).filter(RecyclingCenter::allowsOperatorAccess)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Center access is required for this request."));
    }

    private CollectionRequest assignedRequest(RecyclingCenter center, String id) {
        return requests.findByIdAndCenterId(id, center.getId()).orElseThrow(CollectionRequestService::requestNotFound);
    }

    private static ApiException requestNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Collection request not found.");
    }

    private static void requireStatus(CollectionRequest request, Status status, String message) {
        if (request.getStatus() != status) throw new ApiException(HttpStatus.CONFLICT, message);
    }

    private static void requireActiveCenter(RecyclingCenter center) {
        if (!center.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "An active approved center is required for this action.");
        }
    }

    private static void requireMethod(RecyclingCenter center, CollectionMethod method) {
        if (method == CollectionMethod.PICKUP && !center.isPickupAvailable()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This center does not offer pickup.");
        }
        if (method == CollectionMethod.DROP_OFF && !center.isDropOffAvailable()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This center does not offer drop-off.");
        }
    }

    private static RequestDtos.Details assignedDetails(CollectionRequest request, RecyclingCenter center) {
        List<StaffAction> actions = switch (request.getStatus()) {
            case PENDING -> center.isActive() ? List.of(StaffAction.ACCEPT, StaffAction.REJECT) : List.of(StaffAction.REJECT);
            case ACCEPTED -> center.isActive() ? List.of(StaffAction.SCHEDULE) : List.of(StaffAction.CANCEL);
            case SCHEDULED -> List.of(StaffAction.RECEIVE, StaffAction.CANCEL);
            case RECEIVED -> List.of(StaffAction.START_PROCESSING);
            case PROCESSING -> request.allReceivedDevicesHaveOutcomes()
                    ? List.of(StaffAction.RECORD_OUTCOMES, StaffAction.COMPLETE) : List.of(StaffAction.RECORD_OUTCOMES);
            default -> List.of();
        };
        return RequestDtos.Details.from(request, true, actions, null);
    }

    private static Submission replay(CollectionRequest request, String fingerprint) {
        if (!request.getSubmissionFingerprint().equals(fingerprint)) {
            throw new ApiException(HttpStatus.CONFLICT, "This submission key is already used for a different request.");
        }
        return new Submission(RequestDtos.Details.from(request), false);
    }

    private String fingerprint(RequestDtos.Create input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(input)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private synchronized void ensureIndexes() {
        if (indexesReady) return;
        var indexes = mongo.indexOps(CollectionRequest.class);
        indexes.createIndex(new Index().on("requestNumber", Sort.Direction.ASC).unique());
        indexes.createIndex(new Index().on("userId", Sort.Direction.ASC).on("submissionKey", Sort.Direction.ASC).unique());
        indexes.createIndex(new Index().on("userId", Sort.Direction.ASC).on("createdAt", Sort.Direction.DESC));
        indexes.createIndex(new Index().on("centerId", Sort.Direction.ASC).on("createdAt", Sort.Direction.DESC));
        indexesReady = true;
    }
}
