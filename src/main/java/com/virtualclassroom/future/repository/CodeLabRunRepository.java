package com.virtualclassroom.future.repository;

import com.virtualclassroom.future.model.CodeLabRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CodeLabRunRepository extends JpaRepository<CodeLabRun, Long> {
    List<CodeLabRun> findTop10ByUserIdOrderByExecutedAtDesc(Long userId);
}
