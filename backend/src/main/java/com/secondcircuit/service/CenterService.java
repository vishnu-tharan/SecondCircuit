package com.secondcircuit.service;

import com.secondcircuit.dto.CenterDtos;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.repository.RecyclingCenterRepository;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CenterService {

    private final RecyclingCenterRepository centers;
    private final MongoTemplate mongo;
    private boolean ownerIndexReady;

    public CenterService(RecyclingCenterRepository centers, MongoTemplate mongo) {
        this.centers = centers;
        this.mongo = mongo;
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

    public CenterDtos.ApplicationStatus findOwnApplication(String ownerId) {
        return centers.findByOwnerId(ownerId).map(CenterDtos.ApplicationStatus::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "You have not submitted an application."));
    }

    private synchronized void ensureOwnerIndex() {
        if (!ownerIndexReady) {
            mongo.indexOps(RecyclingCenter.class).createIndex(new Index().on("ownerId", Sort.Direction.ASC).unique());
            ownerIndexReady = true;
        }
    }
}
