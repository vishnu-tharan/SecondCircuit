package com.secondcircuit.repository;

import com.secondcircuit.model.RecyclingCenter;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RecyclingCenterRepository extends MongoRepository<RecyclingCenter, String> {

    Optional<RecyclingCenter> findByOwnerId(String ownerId);

}
