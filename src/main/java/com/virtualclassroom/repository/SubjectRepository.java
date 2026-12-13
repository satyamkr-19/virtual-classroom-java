package com.virtualclassroom.repository;

import com.virtualclassroom.model.Subject;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubjectRepository extends JpaRepository<Subject, Long> {
    Optional<Subject> findByCode(String code);
    List<Subject> findByBranchAndAcademicYearOrderByNameAsc(Branch branch, AcademicYear academicYear);
    List<Subject> findByBranchOrderByAcademicYearAscNameAsc(Branch branch);
    List<Subject> findAllByOrderByBranchAscAcademicYearAscNameAsc();
}
