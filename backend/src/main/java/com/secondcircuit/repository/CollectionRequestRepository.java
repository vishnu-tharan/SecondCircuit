package com.secondcircuit.repository;

import com.secondcircuit.model.CollectionRequest;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CollectionRequestRepository extends MongoRepository<CollectionRequest, String> {

    Page<CollectionRequest> findByUserId(String userId, Pageable page);

    Page<CollectionRequest> findByCenterId(String centerId, Pageable page);

    Page<CollectionRequest> findByCenterIdAndStatus(String centerId, CollectionRequest.Status status, Pageable page);

    Optional<CollectionRequest> findByIdAndUserId(String id, String userId);

    Optional<CollectionRequest> findByIdAndCenterId(String id, String centerId);

    Optional<CollectionRequest> findByUserIdAndSubmissionKey(String userId, String submissionKey);
}
