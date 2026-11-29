package com.secondcircuit.service;

import com.secondcircuit.dto.RequestDtos;
import com.secondcircuit.dto.RequestDtos.StaffAction;
import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.CollectionRequest.Status;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.RecyclingCenter.CollectionMethod;
import com.secondcircuit.repository.CollectionRequestRepository;
import com.secondcircuit.repository.RecyclingCenterRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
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

    public RequestDtos.RequestPage list(String userId, int page) {
        return pageOf(requests.findByUserId(userId, requestPage(page)));
    }

    public RequestDtos.RequestPage listAssigned(String operatorId, int page, Status status) {
        RecyclingCenter center = operatorCenter(operatorId);
        PageRequest paging = requestPage(page);
        var records = status == null ? requests.findByCenterId(center.getId(), paging)
                : requests.findByCenterIdAndStatus(center.getId(), status, paging);
        return pageOf(records);
    }

    private static PageRequest requestPage(int page) {
        if (page < 0 || page > Integer.MAX_VALUE / PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid page.");
        }
        return PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    private static RequestDtos.RequestPage pageOf(Page<CollectionRequest> records) {
        return new RequestDtos.RequestPage(records.map(RequestDtos.Summary::from).getContent(),
                records.getNumber(), records.getTotalPages());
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

    public RequestDtos.Details cancel(String userId, String id, RequestDtos.Cancellation input, boolean centerStaff) {
        var owned = requests.findByIdAndUserId(id, userId);
        if (owned.isPresent()) return cancelOwned(userId, owned.get(), input.reason());
        if (!centerStaff) throw requestNotFound();

        RecyclingCenter center = operatorCenter(userId);
        CollectionRequest request = assignedRequest(center, id);
        if (request.getStatus() == Status.CANCELLED) {
            return assignedDetails(request, center);
        }
        requireStatus(request, Status.SCHEDULED, "Center staff can cancel a scheduled request after coordinating with the user.");
        if (input.reason() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the reason for cancelling this scheduled request.");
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
            case ACCEPTED -> center.isActive() ? List.of(StaffAction.SCHEDULE) : List.of();
            case SCHEDULED -> List.of(StaffAction.CANCEL);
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
