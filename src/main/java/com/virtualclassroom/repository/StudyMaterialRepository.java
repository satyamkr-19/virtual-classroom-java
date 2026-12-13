package com.virtualclassroom.repository;

import com.virtualclassroom.model.StudyMaterial;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.MaterialType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StudyMaterialRepository extends JpaRepository<StudyMaterial, Long> {
    List<StudyMaterial> findAllByOrderByCreatedAtDesc();
    List<StudyMaterial> findBySubjectIdOrderByCreatedAtDesc(Long subjectId);
    List<StudyMaterial> findByUploadedByIdOrderByCreatedAtDesc(Long userId);
    long countByType(MaterialType type);

    @Query("""
        SELECT m FROM StudyMaterial m
        WHERE (:subjectId IS NULL OR m.subject.id = :subjectId)
          AND (:type IS NULL OR m.type = :type)
          AND (:branch IS NULL OR m.subject.branch = :branch)
          AND (:year IS NULL OR m.subject.academicYear = :year)
          AND (:query IS NULL OR :query = '' OR LOWER(m.title) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(COALESCE(m.description, '')) LIKE LOWER(CONCAT('%', :query, '%')))
        ORDER BY m.createdAt DESC
    """)
    List<StudyMaterial> searchWithYear(@Param("subjectId") Long subjectId,
                                       @Param("type") MaterialType type,
                                       @Param("branch") Branch branch,
                                       @Param("year") AcademicYear year,
                                       @Param("query") String query);

    default List<StudyMaterial> search(Long subjectId, MaterialType type, Branch branch, String query) {
        return searchWithYear(subjectId, type, branch, null, query);
    }
}
