package com.intentcoral.activities;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ActivityRepository extends MongoRepository<Activity, String> {
    // Spring Data derives the query from the method name; served by contact_created_idx.
    Page<Activity> findByContactIdOrderByCreatedAtDesc(long contactId, Pageable pageable);
}
