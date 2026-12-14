package com.virtualclassroom.repository;

import com.virtualclassroom.model.ContactMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Repository for querying submitted contact and support messages.
 */
public interface ContactMessageRepository extends JpaRepository<ContactMessage, Long> {
    List<ContactMessage> findAllByOrderByCreatedAtDesc();
    long countByStatus(String status);
}
