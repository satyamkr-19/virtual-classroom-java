package com.virtualclassroom.service;

import com.virtualclassroom.model.enums.AccountStatus;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.MaterialType;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AnalyticsService {

    private final UserRepository userRepository;
    private final StudyMaterialRepository materialRepository;
    private final DoubtQuestionRepository doubtRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository attemptRepository;
    private final AssignmentRepository assignmentRepository;
    private final long cacheTtlMs;

    private volatile Map<String, Object> cachedSummary;
    private volatile long cacheExpiresAt = 0L;

    public AnalyticsService(UserRepository userRepository,
                            StudyMaterialRepository materialRepository,
                            DoubtQuestionRepository doubtRepository,
                            QuizRepository quizRepository,
                            QuizAttemptRepository attemptRepository,
                            AssignmentRepository assignmentRepository,
                            @Value("${app.analytics.cache-ms:10000}") long cacheTtlMs) {
        this.userRepository = userRepository;
        this.materialRepository = materialRepository;
        this.doubtRepository = doubtRepository;
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.assignmentRepository = assignmentRepository;
        this.cacheTtlMs = Math.max(0L, cacheTtlMs);
    }

    public Map<String, Object> getPlatformSummary() {
        long now = System.currentTimeMillis();
        if (cacheTtlMs > 0 && cachedSummary != null && now < cacheExpiresAt) {
            return cachedSummary;
        }

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalStudents", userRepository.countByRoleAndStatus(Role.STUDENT, AccountStatus.APPROVED));
        stats.put("totalFaculty", userRepository.countByRoleAndStatus(Role.FACULTY, AccountStatus.APPROVED));
        stats.put("pendingStudents", userRepository.countByRoleAndStatus(Role.STUDENT, AccountStatus.PENDING));
        stats.put("pendingFaculty", userRepository.countByRoleAndStatus(Role.FACULTY, AccountStatus.PENDING));
        stats.put("totalMaterials", materialRepository.count());
        stats.put("totalDoubts", doubtRepository.count());
        stats.put("resolvedDoubts", doubtRepository.countByResolved(true));
        stats.put("openDoubts", doubtRepository.countByResolved(false));
        stats.put("totalQuizzes", quizRepository.count());
        stats.put("totalAssignments", assignmentRepository.count());

        Map<String, Long> studentsByBranch = new LinkedHashMap<>();
        for (Branch b : Branch.values()) {
            studentsByBranch.put(b.name(), userRepository.countByRoleAndStatusAndBranch(Role.STUDENT, AccountStatus.APPROVED, b));
        }
        stats.put("studentsByBranch", Collections.unmodifiableMap(studentsByBranch));

        Map<String, Long> materialsByType = new LinkedHashMap<>();
        for (MaterialType t : MaterialType.values()) {
            materialsByType.put(t.name(), materialRepository.countByType(t));
        }
        stats.put("materialsByType", Collections.unmodifiableMap(materialsByType));

        Double avgObj = attemptRepository.findAveragePercentage();
        double avgQuizScore = avgObj != null ? avgObj : 0.0;
        stats.put("avgQuizScore", Math.round(avgQuizScore));
        stats.put("totalQuizAttempts", attemptRepository.count());

        Map<String, Object> snapshot = Collections.unmodifiableMap(stats);
        if (cacheTtlMs > 0) {
            this.cachedSummary = snapshot;
            this.cacheExpiresAt = now + cacheTtlMs;
        }
        return snapshot;
    }
}
