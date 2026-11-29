package com.secondcircuit.service;

import com.secondcircuit.dto.RequestDtos;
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
        if (page < 0 || page > Integer.MAX_VALUE / PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid page.");
        }
        Page<CollectionRequest> records = requests.findByUserId(userId, PageRequest.of(page, PAGE_SIZE,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return new RequestDtos.RequestPage(records.map(RequestDtos.Summary::from).getContent(), page, records.getTotalPages());
    }

    public RequestDtos.Details details(String userId, String id) {
        return RequestDtos.Details.from(ownedRequest(userId, id));
    }

    public RequestDtos.Details cancel(String userId, String id, RequestDtos.Cancellation input) {
        CollectionRequest request = ownedRequest(userId, id);
        if (request.getStatus() == Status.CANCELLED) {
            return RequestDtos.Details.from(request);
        }
        if (!request.canCancel()) {
            throw new ApiException(HttpStatus.CONFLICT, "Only pending or accepted requests can be cancelled here.");
        }
        request.cancel(users.profile(userId).name(), input.reason());
        return RequestDtos.Details.from(requests.save(request));
    }

    private RecyclingCenter collectionCenter(RequestDtos.Create input) {
        RecyclingCenter center = centers.findById(input.centerId())
                .filter(value -> value.isActive() && value.getVerificationStatus() == RecyclingCenter.VerificationStatus.APPROVED)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Choose an active approved recycling center."));
        if (input.collectionMethod() == CollectionMethod.PICKUP) {
            if (!center.isPickupAvailable()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "This center does not offer pickup.");
            }
            if (input.collectionAddress() == null || input.contactPhone() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a pickup address and contact phone number.");
            }
        } else if (!center.isDropOffAvailable()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This center does not offer drop-off.");
        }
        if (input.devices().stream().anyMatch(device -> !center.getAcceptedCategories().contains(device.category()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose device categories accepted by this center.");
        }
        return center;
    }

    private CollectionRequest ownedRequest(String userId, String id) {
        return requests.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Collection request not found."));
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
        indexesReady = true;
    }
}
