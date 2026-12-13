package com.virtualclassroom.future.service;

import com.virtualclassroom.future.model.FocusSessionLog;
import com.virtualclassroom.future.repository.AttendanceRecordRepository;
import com.virtualclassroom.future.repository.CodeLabRunRepository;
import com.virtualclassroom.future.repository.FocusSessionLogRepository;
import com.virtualclassroom.model.*;
import com.virtualclassroom.model.enums.AccountStatus;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.repository.*;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class GamificationService {

    private final UserRepository userRepository;
    private final MaterialProgressRepository progressRepository;
    private final QuizAttemptRepository attemptRepository;
    private final DoubtQuestionRepository doubtRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final StudyMaterialRepository materialRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final CodeLabRunRepository codeLabRunRepository;
    private final FocusSessionLogRepository focusRepo;

    public GamificationService(UserRepository userRepository,
                               MaterialProgressRepository progressRepository,
                               QuizAttemptRepository attemptRepository,
                               DoubtQuestionRepository doubtRepository,
                               AssignmentSubmissionRepository submissionRepository,
                               StudyMaterialRepository materialRepository,
                               AttendanceRecordRepository attendanceRepository,
                               CodeLabRunRepository codeLabRunRepository,
                               FocusSessionLogRepository focusRepo) {
        this.userRepository = userRepository;
        this.progressRepository = progressRepository;
        this.attemptRepository = attemptRepository;
        this.doubtRepository = doubtRepository;
        this.submissionRepository = submissionRepository;
        this.materialRepository = materialRepository;
        this.attendanceRepository = attendanceRepository;
        this.codeLabRunRepository = codeLabRunRepository;
        this.focusRepo = focusRepo;
    }

    public StudentGamificationProfile getStudentProfile(User student) {
        long materialsCompleted = progressRepository.countByStudentIdAndCompletedTrue(student.getId());
        List<QuizAttempt> attempts = attemptRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId());
        long doubtsAsked = doubtRepository.findByAskedByIdOrderByCreatedAtDesc(student.getId()).size();
        long submissions = submissionRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId()).size();
        long liveClassesAttended = attendanceRepository.countByStudentId(student.getId());
        long codeRuns = codeLabRunRepository.findTop10ByUserIdOrderByExecutedAtDesc(student.getId()).stream()
                .filter(r -> r.isSuccess()).count();
        List<FocusSessionLog> focusLogs = focusRepo.findByUserId(student.getId());
        int totalFocusMinutes = focusLogs.stream().mapToInt(FocusSessionLog::getFocusMinutes).sum();

        double avgQuiz = attempts.stream().mapToInt(QuizAttempt::getPercentage).average().orElse(0.0);
        long xp = (materialsCompleted * 25)
                + (attempts.size() * 40L)
                + (submissions * 50)
                + (doubtsAsked * 15)
                + (liveClassesAttended * 30)
                + (codeRuns * 10)
                + (focusLogs.size() * 15L);

        int level = (int) (xp / 100) + 1;
        List<String> badges = new ArrayList<>();
        if (materialsCompleted >= 1) badges.add("First Steps (Completed Material)");
        if (attempts.stream().anyMatch(a -> a.getPercentage() >= 80)) badges.add("Quiz Ace (80%+ Score)");
        if (doubtsAsked >= 1) badges.add("Curious Mind (Doubt Explorer)");
        if (submissions >= 1) badges.add("On-Time Submitter");
        if (liveClassesAttended >= 1) badges.add("Live Attendee");
        if (codeRuns >= 1) badges.add("Java Coder");
        if (totalFocusMinutes >= 25) badges.add("Deep Focus Scholar");

        return new StudentGamificationProfile(
                student, xp, level, Math.round(avgQuiz),
                materialsCompleted, attempts.size(), submissions, liveClassesAttended, totalFocusMinutes, badges
        );
    }

    public List<StudentGamificationProfile> getLeaderboard() {
        return userRepository.findByRoleAndStatusOrderByCreatedAtDesc(Role.STUDENT, AccountStatus.APPROVED)
                .stream()
                .map(this::getStudentProfile)
                .sorted(Comparator.comparingLong(StudentGamificationProfile::xp).reversed())
                .toList();
    }

    public List<StudyMaterial> getRecommendedMaterials(User student) {
        Set<Long> completedIds = progressRepository.findByStudentId(student.getId()).stream()
                .filter(MaterialProgress::isCompleted)
                .map(p -> p.getMaterial().getId())
                .collect(java.util.stream.Collectors.toSet());

        List<QuizAttempt> attempts = attemptRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId());
        Set<Long> weakSubjectIds = attempts.stream()
                .filter(a -> a.getPercentage() < 70)
                .map(a -> a.getQuiz().getSubject().getId())
                .collect(java.util.stream.Collectors.toSet());

        List<StudyMaterial> all = materialRepository.findAllByOrderByCreatedAtDesc();
        return all.stream()
                .filter(m -> !completedIds.contains(m.getId()))
                .sorted(Comparator.comparing((StudyMaterial m) -> weakSubjectIds.contains(m.getSubject().getId())).reversed()
                        .thenComparing(m -> m.getSubject().getBranch() == student.getBranch()).reversed())
                .limit(6)
                .toList();
    }

    public List<AtRiskAlert> getAtRiskStudents() {
        List<AtRiskAlert> alerts = new ArrayList<>();
        for (User s : userRepository.findByRoleAndStatusOrderByCreatedAtDesc(Role.STUDENT, AccountStatus.APPROVED)) {
            StudentGamificationProfile prof = getStudentProfile(s);
            List<String> reasons = new ArrayList<>();
            if (prof.materialsCompleted() == 0) reasons.add("No study materials completed");
            if (prof.quizzesTaken() > 0 && prof.avgQuizScore() < 50) reasons.add("Low quiz avg (" + prof.avgQuizScore() + "%)");
            if (prof.assignmentsSubmitted() == 0) reasons.add("No assignments submitted");
            if (!reasons.isEmpty()) {
                alerts.add(new AtRiskAlert(s, prof.xp(), String.join(" • ", reasons)));
            }
        }
        return alerts;
    }

    public record StudentGamificationProfile(
            User student, long xp, int level, long avgQuizScore,
            long materialsCompleted, int quizzesTaken, long assignmentsSubmitted,
            long liveClassesAttended, int totalFocusMinutes, List<String> badges) {}

    public record AtRiskAlert(User student, long xp, String reason) {}
}
