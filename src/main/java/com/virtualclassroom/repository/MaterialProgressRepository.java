package com.virtualclassroom.repository;

import com.virtualclassroom.model.MaterialProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MaterialProgressRepository extends JpaRepository<MaterialProgress, Long> {
    Optional<MaterialProgress> findByStudentIdAndMaterialId(Long studentId, Long materialId);
    List<MaterialProgress> findByStudentId(Long studentId);
    long countByStudentIdAndCompletedTrue(Long studentId);
    void deleteByMaterialId(Long materialId);
}
