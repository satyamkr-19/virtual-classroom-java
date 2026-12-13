package com.virtualclassroom.repository;

import com.virtualclassroom.model.Quiz;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizRepository extends JpaRepository<Quiz, Long> {
    List<Quiz> findAllByOrderByCreatedAtDesc();
    List<Quiz> findByPublishedTrueOrderByCreatedAtDesc();
    List<Quiz> findBySubjectIdAndPublishedTrueOrderByCreatedAtDesc(Long subjectId);
    List<Quiz> findByCreatedByIdOrderByCreatedAtDesc(Long userId);
}
