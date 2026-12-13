package com.virtualclassroom.future.controller;

import com.virtualclassroom.future.service.GamificationService;
import com.virtualclassroom.service.AnalyticsService;
import com.virtualclassroom.service.AssessmentService;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class FutureApiController {

    private final ClassroomService classroomService;
    private final AssessmentService assessmentService;
    private final AnalyticsService analyticsService;
    private final GamificationService gamificationService;
    private final UserService userService;

    public FutureApiController(ClassroomService classroomService,
                               AssessmentService assessmentService,
                               AnalyticsService analyticsService,
                               GamificationService gamificationService,
                               UserService userService) {
        this.classroomService = classroomService;
        this.assessmentService = assessmentService;
        this.analyticsService = analyticsService;
        this.gamificationService = gamificationService;
        this.userService = userService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "service", "virtual-classroom", "timestamp", Instant.now().toString());
    }

    @GetMapping("/subjects")
    public List<Map<String, Object>> subjects() {
        return classroomService.getAllSubjects().stream()
                .map(s -> Map.<String, Object>of(
                        "id", s.getId(),
                        "code", s.getCode(),
                        "name", s.getName(),
                        "branch", s.getBranch().name(),
                        "year", s.getAcademicYear().name()
                ))
                .toList();
    }

    @GetMapping("/materials")
    public List<Map<String, Object>> materials() {
        return classroomService.searchMaterials(null, null, null, null).stream()
                .map(m -> Map.<String, Object>of(
                        "id", m.getId(),
                        "title", m.getTitle(),
                        "type", m.getType().name(),
                        "subjectCode", m.getSubject().getCode(),
                        "uploadedBy", m.getUploadedBy().getFullName()
                ))
                .toList();
    }

    @GetMapping("/quizzes")
    public List<Map<String, Object>> quizzes(Authentication authentication) {
        var user = userService.getByUsername(authentication.getName());
        return assessmentService.getQuizzesForUser(user).stream()
                .map(q -> Map.<String, Object>of(
                        "id", q.getId(),
                        "title", q.getTitle(),
                        "subjectCode", q.getSubject().getCode(),
                        "timeLimitMinutes", q.getTimeLimitMinutes(),
                        "questionCount", q.getQuestions().size(),
                        "totalMarks", q.getTotalMarks()
                ))
                .toList();
    }

    @GetMapping("/analytics")
    public Map<String, Object> analytics() {
        return analyticsService.getPlatformSummary();
    }

    @GetMapping("/leaderboard")
    public List<Map<String, Object>> leaderboard() {
        return gamificationService.getLeaderboard().stream()
                .map(p -> Map.<String, Object>of(
                        "username", p.student().getUsername(),
                        "fullName", p.student().getFullName(),
                        "branch", p.student().getBranch() != null ? p.student().getBranch().name() : "",
                        "xp", p.xp(),
                        "level", p.level(),
                        "badges", p.badges()
                ))
                .toList();
    }
}
