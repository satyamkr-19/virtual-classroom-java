package com.virtualclassroom.future.repository;

import com.virtualclassroom.future.model.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {
    Optional<AttendanceRecord> findBySessionIdAndStudentId(Long sessionId, Long studentId);
    List<AttendanceRecord> findBySessionIdOrderByJoinedAtAsc(Long sessionId);
    long countByStudentId(Long studentId);
}
