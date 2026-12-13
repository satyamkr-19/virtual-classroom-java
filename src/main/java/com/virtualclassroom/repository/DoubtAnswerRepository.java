package com.virtualclassroom.repository;

import com.virtualclassroom.model.DoubtAnswer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DoubtAnswerRepository extends JpaRepository<DoubtAnswer, Long> {
    List<DoubtAnswer> findByQuestionIdOrderByIsAcceptedDescUpvotesDescCreatedAtAsc(Long questionId);
}
