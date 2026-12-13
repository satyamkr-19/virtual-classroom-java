package com.virtualclassroom.future.repository;

import com.virtualclassroom.future.model.LiveSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LiveSessionRepository extends JpaRepository<LiveSession, Long> {
    List<LiveSession> findAllByOrderByScheduledAtDesc();
}
