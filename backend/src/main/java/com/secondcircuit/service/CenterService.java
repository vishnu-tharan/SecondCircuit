package com.secondcircuit.service;

import com.secondcircuit.dto.CenterDtos;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.RecyclingCenter.VerificationStatus;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.RecyclingCenterRepository;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CenterService {

    private final RecyclingCenterRepository centers;
    private final MongoTemplate mongo;
    private final UserService users;
    private boolean ownerIndexReady;

    public CenterService(RecyclingCenterRepository centers, MongoTemplate mongo, UserService users) {
        this.centers = centers;
        this.mongo = mongo;
        this.users = users;
    }

    public CenterDtos.ApplicationStatus apply(String ownerId, CenterDtos.ApplicationRequest input) {
        if (!input.pickupAvailable() && !input.dropOffAvailable()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select pickup, drop-off, or both.");
        }
        ensureOwnerIndex();
        String reference = input.registrationReference() == null ? "" : input.registrationReference().strip();
        RecyclingCenter application = new RecyclingCenter(ownerId, input.name().strip(), input.contactPerson().strip(),
                input.email().toLowerCase(Locale.ROOT), input.phone(), input.district().strip(), input.town().strip(),
                input.address().strip(), input.openingHours().strip(), input.description().strip(),
                input.acceptedCategories(), input.services(), input.pickupAvailable(), input.dropOffAvailable(), reference);
        try {
            return CenterDtos.ApplicationStatus.from(centers.insert(application));
        } catch (DuplicateKeyException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have a recycling center application.");
        }
    }

    public CenterDtos.OwnedCenter findOwnApplication(String ownerId) {
        return CenterDtos.OwnedCenter.from(findOwnedCenter(ownerId));
    }

    public CenterDtos.OwnedCenter updateContact(String ownerId, CenterDtos.ContactUpdate input) {
        RecyclingCenter center = findOwnedCenter(ownerId);
        if (!center.isActive() || center.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an active approved center can update contact details.");
        }
        center.updateContact(input.contactPerson().strip(), input.email().strip().toLowerCase(Locale.ROOT),
                input.phone().strip(), input.openingHours().strip());
        return CenterDtos.OwnedCenter.from(centers.save(center));
    }

    public Page<CenterDtos.Review> listApplications(Pageable page) {
        return centers.findAll(page).map(CenterDtos.Review::from);
    }

    public CenterDtos.Review approve(String id, String reviewerId) {
        RecyclingCenter center = findCenter(id);
        if (center.getVerificationStatus() == VerificationStatus.PENDING) {
            users.findActiveAccount(center.getOwnerId()).filter(owner -> owner.getRole() == User.Role.USER)
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "The operator must have an active user account."));
            center.recordDecision(VerificationStatus.APPROVED, reviewerId, null);
            // Save the decision first so an interrupted role update can be retried safely.
            center = centers.save(center);
        }
        if (center.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only pending applications can be approved.");
        }
        if (center.isInApproval()) {
            users.grantCenterStaff(center.getOwnerId());
            center.activate();
            center = centers.save(center);
        }
        return CenterDtos.Review.from(center);
    }

    public CenterDtos.Review reject(String id, String reviewerId, String reason) {
        RecyclingCenter center = findCenter(id);
        if (center.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Only pending applications can be rejected.");
        }
        center.recordDecision(VerificationStatus.REJECTED, reviewerId, reason.strip());
        return CenterDtos.Review.from(centers.save(center));
    }

    public CenterDtos.Review suspend(String id, String reviewerId) {
        RecyclingCenter center = findCenter(id);
        if (center.getVerificationStatus() == VerificationStatus.SUSPENDED) {
            return CenterDtos.Review.from(center);
        }
        if (center.getVerificationStatus() != VerificationStatus.APPROVED || !center.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "Only active approved centers can be suspended.");
        }
        center.recordDecision(VerificationStatus.SUSPENDED, reviewerId, null);
        return CenterDtos.Review.from(centers.save(center));
    }

    private RecyclingCenter findOwnedCenter(String ownerId) {
        return centers.findByOwnerId(ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "You have not submitted an application."));
    }

    private RecyclingCenter findCenter(String id) {
        return centers.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Recycling center not found."));
    }

    private synchronized void ensureOwnerIndex() {
        if (!ownerIndexReady) {
            mongo.indexOps(RecyclingCenter.class).createIndex(new Index().on("ownerId", Sort.Direction.ASC).unique());
            ownerIndexReady = true;
        }
    }
}
