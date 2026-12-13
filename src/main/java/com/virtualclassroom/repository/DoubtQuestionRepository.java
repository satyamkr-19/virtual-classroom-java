package com.virtualclassroom.repository;

import com.virtualclassroom.model.DoubtQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DoubtQuestionRepository extends JpaRepository<DoubtQuestion, Long> {
    List<DoubtQuestion> findAllByOrderByCreatedAtDesc();
    List<DoubtQuestion> findByAskedByIdOrderByCreatedAtDesc(Long userId);
    long countByResolved(boolean resolved);

    @Query("""
        SELECT q FROM DoubtQuestion q
        WHERE (:subjectId IS NULL OR q.subject.id = :subjectId)
          AND (:resolved IS NULL OR q.resolved = :resolved)
          AND (:query IS NULL OR :query = '' OR LOWER(q.title) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(q.content) LIKE LOWER(CONCAT('%', :query, '%')))
        ORDER BY q.createdAt DESC
    """)
    List<DoubtQuestion> search(@Param("subjectId") Long subjectId,
                               @Param("resolved") Boolean resolved,
                               @Param("query") String query);
}
