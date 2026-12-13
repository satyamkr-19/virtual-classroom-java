package com.virtualclassroom.future.repository;

import com.virtualclassroom.future.model.StudyTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudyTaskRepository extends JpaRepository<StudyTask, Long> {
    List<StudyTask> findByUserIdOrderByCompletedAscCreatedAtDesc(Long userId);
    long countByUserId(Long userId);
}
