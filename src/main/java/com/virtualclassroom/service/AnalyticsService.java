package com.virtualclassroom.service;

import com.virtualclassroom.model.QuizAttempt;
import com.virtualclassroom.model.enums.AccountStatus;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.MaterialType;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.repository.*;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AnalyticsService {

    private final UserRepository userRepository;
    private final StudyMaterialRepository materialRepository;
    private final DoubtQuestionRepository doubtRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository attemptRepository;
    private final AssignmentRepository assignmentRepository;

    public AnalyticsService(UserRepository userRepository,
                            StudyMaterialRepository materialRepository,
                            DoubtQuestionRepository doubtRepository,
                            QuizRepository quizRepository,
                            QuizAttemptRepository attemptRepository,
                            AssignmentRepository assignmentRepository) {
        this.userRepository = userRepository;
        this.materialRepository = materialRepository;
        this.doubtRepository = doubtRepository;
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.assignmentRepository = assignmentRepository;
    }

    public Map<String, Object> getPlatformSummary() {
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
        stats.put("studentsByBranch", studentsByBranch);

        Map<String, Long> materialsByType = new LinkedHashMap<>();
        for (MaterialType t : MaterialType.values()) {
            materialsByType.put(t.name(), materialRepository.countByType(t));
        }
        stats.put("materialsByType", materialsByType);

        List<QuizAttempt> allAttempts = attemptRepository.findAll();
        double avgQuizScore = allAttempts.stream()
                .mapToInt(QuizAttempt::getPercentage)
                .average()
                .orElse(0.0);
        stats.put("avgQuizScore", Math.round(avgQuizScore));
        stats.put("totalQuizAttempts", allAttempts.size());
        return stats;
    }
}
