package com.virtualclassroom.future.repository;

import com.virtualclassroom.future.model.FocusSessionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FocusSessionLogRepository extends JpaRepository<FocusSessionLog, Long> {
    List<FocusSessionLog> findTop15ByUserIdOrderByCompletedAtDesc(Long userId);
    List<FocusSessionLog> findByUserId(Long userId);
}
