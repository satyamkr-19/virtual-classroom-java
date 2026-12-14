package com.virtualclassroom.repository;

import com.virtualclassroom.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {
    List<QuizAttempt> findByStudentIdOrderBySubmittedAtDesc(Long studentId);
    List<QuizAttempt> findByQuizIdOrderBySubmittedAtDesc(Long quizId);
    boolean existsByQuizIdAndStudentId(Long quizId, Long studentId);
    void deleteByQuizId(Long quizId);

    @Query("SELECT COALESCE(AVG(CASE WHEN q.totalMarks > 0 THEN (q.score * 100.0 / q.totalMarks) ELSE 0 END), 0) FROM QuizAttempt q")
    Double findAveragePercentage();
}
