package com.secondcircuit.repository;

import com.secondcircuit.model.CollectionRequest;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CollectionRequestRepository extends MongoRepository<CollectionRequest, String> {

    Optional<CollectionRequest> findByIdAndUserId(String id, String userId);

    Optional<CollectionRequest> findByIdAndCenterId(String id, String centerId);

    Optional<CollectionRequest> findByUserIdAndSubmissionKey(String userId, String submissionKey);
}
