package com.virtualclassroom.repository;

import com.virtualclassroom.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {
    List<QuizAttempt> findByStudentIdOrderBySubmittedAtDesc(Long studentId);
    List<QuizAttempt> findByQuizIdOrderBySubmittedAtDesc(Long quizId);
    boolean existsByQuizIdAndStudentId(Long quizId, Long studentId);
    void deleteByQuizId(Long quizId);
}
