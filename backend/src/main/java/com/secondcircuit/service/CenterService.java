package com.secondcircuit.service;

import com.secondcircuit.dto.CenterDtos;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.RecyclingCenter.CollectionMethod;
import com.secondcircuit.model.RecyclingCenter.VerificationStatus;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.RecyclingCenterRepository;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CenterService {

    private static final int DIRECTORY_PAGE_SIZE = 12;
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
        var existing = centers.findByOwnerId(ownerId);
        if (existing.isPresent()) {
            RecyclingCenter center = existing.get();
            if (center.getVerificationStatus() != VerificationStatus.REJECTED) {
                throw new ApiException(HttpStatus.CONFLICT, "You already have a recycling center application.");
            }
            center.resubmit(input.name().strip(), input.contactPerson().strip(),
                    input.email().toLowerCase(Locale.ROOT), input.phone(), input.district().strip(), input.town().strip(),
                    input.address().strip(), input.openingHours().strip(), input.description().strip(),
                    input.acceptedCategories(), input.services(), input.pickupAvailable(), input.dropOffAvailable(), reference);
            return CenterDtos.ApplicationStatus.from(centers.save(center));
        }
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

    public CenterDtos.DirectoryPage listPublicCenters(CenterDtos.DirectoryFilters filters) {
        Query query = publicCenters();
        addTextFilter(query, "name", filters.search());
        addTextFilter(query, "district", filters.district());
        addTextFilter(query, "town", filters.town());
        if (filters.category() != null) {
            query.addCriteria(Criteria.where("acceptedCategories").is(filters.category()));
        }
        if (filters.method() != null) {
            String field = filters.method() == CollectionMethod.PICKUP ? "pickupAvailable" : "dropOffAvailable";
            query.addCriteria(Criteria.where(field).is(true));
        }

        int pageNumber = filters.page() == null ? 0 : filters.page();
        Pageable page = PageRequest.of(pageNumber, DIRECTORY_PAGE_SIZE, Sort.by("name", "id"));
        long total = mongo.count(query, RecyclingCenter.class);
        List<CenterDtos.PublicCenter> items = page.getOffset() >= total ? List.of()
                : mongo.find(query.with(page), RecyclingCenter.class).stream().map(CenterDtos.PublicCenter::from).toList();
        return new CenterDtos.DirectoryPage(items, pageNumber, new PageImpl<>(items, page, total).getTotalPages());
    }

    public CenterDtos.PublicCenter publicCenter(String id) {
        Query query = publicCenters().addCriteria(Criteria.where("id").is(id));
        RecyclingCenter center = mongo.findOne(query, RecyclingCenter.class);
        if (center == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "This recycling center is unavailable in the public directory.");
        }
        return CenterDtos.PublicCenter.from(center);
    }

    private static Query publicCenters() {
        return Query.query(Criteria.where("verificationStatus").is(VerificationStatus.APPROVED).and("active").is(true));
    }

    private static void addTextFilter(Query query, String field, String text) {
        if (text != null && !text.isBlank()) {
            Pattern match = Pattern.compile(Pattern.quote(text.strip()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            query.addCriteria(Criteria.where(field).regex(match));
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
        if (center.getVerificationStatus() != VerificationStatus.PENDING && !center.isInApproval()) {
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

    public CenterDtos.Review reactivate(String id, String reviewerId) {
        RecyclingCenter center = findCenter(id);
        if (center.getVerificationStatus() == VerificationStatus.APPROVED && center.isActive()) {
            return CenterDtos.Review.from(center);
        }
        if (center.getVerificationStatus() != VerificationStatus.SUSPENDED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only suspended centers can be reactivated.");
        }
        users.findActiveAccount(center.getOwnerId())
                .filter(owner -> owner.getRole() == User.Role.USER || owner.getRole() == User.Role.CENTER_STAFF)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                        "The operator must have an active account before reactivating this center."));
        center.recordDecision(VerificationStatus.APPROVED, reviewerId, null);
        center = centers.save(center);
        users.grantCenterStaff(center.getOwnerId());
        center.activate();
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
