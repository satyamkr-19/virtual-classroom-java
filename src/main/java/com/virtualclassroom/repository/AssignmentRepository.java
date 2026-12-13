package com.virtualclassroom.repository;

import com.virtualclassroom.model.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findAllByOrderByCreatedAtDesc();
    List<Assignment> findBySubjectIdOrderByDueDateAsc(Long subjectId);
    List<Assignment> findByCreatedByIdOrderByCreatedAtDesc(Long userId);
}
