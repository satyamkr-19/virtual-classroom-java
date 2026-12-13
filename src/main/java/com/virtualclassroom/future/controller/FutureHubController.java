package com.virtualclassroom.future.controller;

import com.virtualclassroom.future.model.AttendanceRecord;
import com.virtualclassroom.future.model.LiveSession;
import com.virtualclassroom.future.repository.AttendanceRecordRepository;
import com.virtualclassroom.future.repository.LiveSessionRepository;
import com.virtualclassroom.future.service.AiStudyService;
import com.virtualclassroom.future.service.ChatbotService;
import com.virtualclassroom.future.service.CodeLabService;
import com.virtualclassroom.future.service.DeadlineReminderScheduler;
import com.virtualclassroom.future.service.GamificationService;
import com.virtualclassroom.future.service.PdfCertificateService;
import com.virtualclassroom.future.service.StudyPlannerService;
import com.virtualclassroom.model.Quiz;
import com.virtualclassroom.model.QuizQuestion;
import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.service.AssessmentService;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Controller
@RequestMapping("/future")
public class FutureHubController {

    private final ClassroomService classroomService;
    private final AssessmentService assessmentService;
    private final UserService userService;
    private final AiStudyService aiStudyService;
    private final ChatbotService chatbotService;
    private final CodeLabService codeLabService;
    private final GamificationService gamificationService;
    private final DeadlineReminderScheduler schedulerService;
    private final LiveSessionRepository liveSessionRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final PdfCertificateService pdfCertificateService;
    private final StudyPlannerService studyPlannerService;

    public FutureHubController(ClassroomService classroomService,
                               AssessmentService assessmentService,
                               UserService userService,
                               AiStudyService aiStudyService,
                               ChatbotService chatbotService,
                               CodeLabService codeLabService,
                               GamificationService gamificationService,
                               DeadlineReminderScheduler schedulerService,
                               LiveSessionRepository liveSessionRepository,
                               AttendanceRecordRepository attendanceRepository,
                               PdfCertificateService pdfCertificateService,
                               StudyPlannerService studyPlannerService) {
        this.classroomService = classroomService;
        this.assessmentService = assessmentService;
        this.userService = userService;
        this.aiStudyService = aiStudyService;
        this.chatbotService = chatbotService;
        this.codeLabService = codeLabService;
        this.gamificationService = gamificationService;
        this.schedulerService = schedulerService;
        this.liveSessionRepository = liveSessionRepository;
        this.attendanceRepository = attendanceRepository;
        this.pdfCertificateService = pdfCertificateService;
        this.studyPlannerService = studyPlannerService;
    }

    @GetMapping
    public String hub(Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        model.addAttribute("quizzes", assessmentService.getQuizzesForUser(user));
        model.addAttribute("liveCount", liveSessionRepository.count());
        if (user.getRole() == Role.STUDENT) {
            model.addAttribute("gamification", gamificationService.getStudentProfile(user));
        }
        return "future/hub";
    }

    // --- 1. AI Learning & Teaching Assistant ---
    @GetMapping("/ai")
    public String aiWorkbench(@RequestParam(required = false) Long materialId,
                              @RequestParam(required = false) Long assignmentId,
                              @RequestParam(required = false) String doubtPrompt,
                              @RequestParam(required = false) Long subjectId,
                              Model model) {
        var materials = classroomService.searchMaterials(null, null, null, null);
        var assignments = assessmentService.getAllAssignments();
        model.addAttribute("materials", materials);
        model.addAttribute("assignments", assignments);
        model.addAttribute("subjects", classroomService.getAllSubjects());

        Long selectedMaterialId = materialId != null ? materialId : (!materials.isEmpty() ? materials.get(0).getId() : null);
        if (selectedMaterialId != null) {
            model.addAttribute("studySummary", aiStudyService.generateSummaryAndFlashcards(selectedMaterialId));
            model.addAttribute("selectedMaterialId", selectedMaterialId);
        }

        if (doubtPrompt != null && !doubtPrompt.isBlank()) {
            model.addAttribute("doubtPrompt", doubtPrompt);
            model.addAttribute("aiAnswer", chatbotService.answerWorkbenchDoubt(doubtPrompt, subjectId));
        }

        if (assignmentId != null) {
            model.addAttribute("selectedAssignmentId", assignmentId);
            model.addAttribute("similarityAlerts", aiStudyService.checkSubmissionSimilarity(assignmentId));
        }
        model.addAttribute("chatbotStatus", chatbotService.getStatus());
        return "future/ai";
    }

    @PostMapping("/ai/chatbot-config")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateChatbotConfig(@RequestParam String provider,
                                      @RequestParam(required = false) String apiKey,
                                      @RequestParam(required = false) String model,
                                      @RequestParam(required = false) String ollamaUrl,
                                      RedirectAttributes redirectAttributes) {
        try {
            chatbotService.configureProvider(provider, apiKey, model, ollamaUrl);
            var status = chatbotService.getStatus();
            redirectAttributes.addFlashAttribute("successMsg",
                    "AI Chatbot engine updated (Preferred: " + status.get("preferredProvider")
                            + ", Active: " + status.get("activeMode") + ").");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/future/ai";
    }

    @PostMapping("/ai/generate-quiz")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String generateQuiz(@RequestParam Long materialId,
                               Authentication authentication,
                               RedirectAttributes redirectAttributes) {
        User creator = userService.getByUsername(authentication.getName());
        Quiz quiz = aiStudyService.generateDraftQuizFromMaterial(materialId, creator);
        redirectAttributes.addFlashAttribute("successMsg",
                "AI draft quiz '" + quiz.getTitle() + "' created with " + quiz.getQuestions().size() + " MCQs!");
        return "redirect:/quizzes/" + quiz.getId();
    }

    // --- 2. Live Classes & Auto-Attendance ---
    @GetMapping("/live")
    public String liveSessions(Model model) {
        var sessions = liveSessionRepository.findAllByOrderByScheduledAtDesc();
        model.addAttribute("sessions", sessions);
        model.addAttribute("subjects", classroomService.getAllSubjects());
        var attendanceMap = new java.util.HashMap<Long, List<AttendanceRecord>>();
        for (LiveSession s : sessions) {
            attendanceMap.put(s.getId(), attendanceRepository.findBySessionIdOrderByJoinedAtAsc(s.getId()));
        }
        model.addAttribute("attendanceMap", attendanceMap);
        return "future/live";
    }

    @PostMapping("/live/create")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String createLiveSession(@RequestParam String title,
                                    @RequestParam(required = false) String description,
                                    @RequestParam Long subjectId,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledAt,
                                    @RequestParam(defaultValue = "60") int durationMinutes,
                                    @RequestParam(required = false) String meetingRoomUrl,
                                    Authentication authentication,
                                    RedirectAttributes redirectAttributes) {
        User host = userService.getByUsername(authentication.getName());
        var subject = classroomService.getSubjectById(subjectId);

        LiveSession session = new LiveSession();
        session.setTitle(title.trim());
        session.setDescription(description != null ? description.trim() : "");
        session.setSubject(subject);
        session.setHost(host);
        session.setScheduledAt(scheduledAt);
        session.setDurationMinutes(Math.max(15, durationMinutes));
        String roomUrl = (meetingRoomUrl == null || meetingRoomUrl.isBlank())
                ? "https://meet.jit.si/VC-" + subject.getCode() + "-" + System.currentTimeMillis()
                : meetingRoomUrl.trim();
        session.setMeetingRoomUrl(roomUrl);
        liveSessionRepository.save(session);

        redirectAttributes.addFlashAttribute("successMsg", "Live class scheduled!");
        return "redirect:/future/live";
    }

    @PostMapping("/live/{id}/join")
    public String joinLiveSession(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        LiveSession session = liveSessionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Live session not found: " + id));
        if (user.getRole() == Role.STUDENT
                && attendanceRepository.findBySessionIdAndStudentId(id, user.getId()).isEmpty()) {
            attendanceRepository.save(new AttendanceRecord(session, user));
        }
        model.addAttribute("liveSession", session);
        model.addAttribute("attendees", attendanceRepository.findBySessionIdOrderByJoinedAtAsc(id));
        return "future/live-room";
    }

    // --- 3. In-Browser Java Code Lab ---
    @GetMapping("/codelab")
    public String codeLab(Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        model.addAttribute("recentRuns", codeLabService.getRecentRuns(user.getId()));
        model.addAttribute("defaultCode", """
                public class Main {
                    public static void main(String[] args) {
                        int[] arr = {10, 22, 35, 47, 59, 71};
                        int target = 47;
                        System.out.println("Binary Search index of " + target + ": " + binarySearch(arr, target));
                    }

                    static int binarySearch(int[] a, int key) {
                        int l = 0, r = a.length - 1;
                        while (l <= r) {
                            int m = l + (r - l) / 2;
                            if (a[m] == key) return m;
                            if (a[m] < key) l = m + 1; else r = m - 1;
                        }
                        return -1;
                    }
                }
                """);
        return "future/codelab";
    }

    @PostMapping("/codelab/run")
    public String runCode(@RequestParam(defaultValue = "Java Lab Exercise") String title,
                          @RequestParam String sourceCode,
                          Authentication authentication,
                          Model model) {
        User user = userService.getByUsername(authentication.getName());
        var run = codeLabService.compileAndRunJava(user, title, sourceCode);
        model.addAttribute("lastRun", run);
        model.addAttribute("defaultCode", sourceCode);
        model.addAttribute("snippetTitle", title);
        model.addAttribute("recentRuns", codeLabService.getRecentRuns(user.getId()));
        return "future/codelab";
    }

    // --- 4. Timed Exam Mode + Gamification + Insights ---
    @GetMapping("/exam/{quizId}")
    public String timedExamMode(@PathVariable Long quizId, Model model) {
        Quiz quiz = assessmentService.getQuizById(quizId);
        List<QuizQuestion> shuffled = new ArrayList<>(quiz.getQuestions());
        Collections.shuffle(shuffled);
        model.addAttribute("quiz", quiz);
        model.addAttribute("shuffledQuestions", shuffled);
        return "future/exam";
    }

    @GetMapping("/gamification")
    public String gamificationAndInsights(Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        model.addAttribute("leaderboard", gamificationService.getLeaderboard());
        model.addAttribute("atRiskAlerts", gamificationService.getAtRiskStudents());
        if (user.getRole() == Role.STUDENT) {
            model.addAttribute("myProfile", gamificationService.getStudentProfile(user));
            model.addAttribute("recommended", gamificationService.getRecommendedMaterials(user));
        }
        return "future/gamification";
    }

    // --- 5. Calendar (.ics) Export ---
    @GetMapping("/calendar.ics")
    public ResponseEntity<byte[]> exportCalendar() {
        byte[] icsBytes = schedulerService.buildIcsCalendar().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/calendar; charset=utf-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"virtual-classroom-schedule.ics\"")
                .body(icsBytes);
    }

    // --- 6. Downloadable PDF Certificate & Transcript ---
    @GetMapping("/certificate.pdf")
    public ResponseEntity<byte[]> downloadOwnCertificate(Authentication authentication) {
        User user = userService.getByUsername(authentication.getName());
        byte[] pdfBytes = pdfCertificateService.generateCertificateAndTranscriptPdf(user);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"virtual-classroom-certificate.pdf\"")
                .body(pdfBytes);
    }

    @GetMapping("/transcript/{studentId}.pdf")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public ResponseEntity<byte[]> downloadStudentTranscript(@PathVariable Long studentId) {
        User student = userService.getById(studentId);
        byte[] pdfBytes = pdfCertificateService.generateCertificateAndTranscriptPdf(student);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"transcript-" + student.getUsername() + ".pdf\"")
                .body(pdfBytes);
    }

    // --- 7. Student Focus Mode (Pomodoro) & Syllabus Planner ---
    @GetMapping("/planner")
    public String studyPlanner(Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        var tasks = studyPlannerService.getOrSeedTasksForUser(user);
        long completedCount = tasks.stream().filter(t -> t.isCompleted()).count();
        int completionPct = tasks.isEmpty() ? 0 : (int) Math.round((completedCount * 100.0) / tasks.size());

        model.addAttribute("tasks", tasks);
        model.addAttribute("completedCount", completedCount);
        model.addAttribute("totalCount", tasks.size());
        model.addAttribute("completionPct", completionPct);
        model.addAttribute("focusSessions", studyPlannerService.getRecentFocusSessions(user.getId()));
        model.addAttribute("totalFocusMinutes", studyPlannerService.getTotalFocusMinutes(user.getId()));
        model.addAttribute("subjects", classroomService.getAllSubjects());
        model.addAttribute("upcomingAssignments", assessmentService.getAllAssignments().stream().limit(4).toList());
        return "future/planner";
    }

    @PostMapping("/planner/tasks/add")
    public String addStudyTask(@RequestParam String title,
                               @RequestParam(required = false) Long subjectId,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate targetDate,
                               Authentication authentication,
                               RedirectAttributes redirectAttributes) {
        User user = userService.getByUsername(authentication.getName());
        try {
            studyPlannerService.addTask(user, subjectId, title, targetDate);
            redirectAttributes.addFlashAttribute("successMsg", "Study task added to checklist.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/future/planner";
    }

    @PostMapping("/planner/tasks/{id}/toggle")
    public String toggleStudyTask(@PathVariable Long id,
                                  Authentication authentication,
                                  RedirectAttributes redirectAttributes) {
        User user = userService.getByUsername(authentication.getName());
        studyPlannerService.toggleTask(user, id);
        return "redirect:/future/planner";
    }

    @PostMapping("/planner/tasks/{id}/delete")
    public String deleteStudyTask(@PathVariable Long id,
                                  Authentication authentication,
                                  RedirectAttributes redirectAttributes) {
        User user = userService.getByUsername(authentication.getName());
        studyPlannerService.deleteTask(user, id);
        redirectAttributes.addFlashAttribute("successMsg", "Study task removed.");
        return "redirect:/future/planner";
    }

    @PostMapping("/planner/focus/log")
    public String logFocusSession(@RequestParam(defaultValue = "25") int focusMinutes,
                                  @RequestParam(required = false) Long subjectId,
                                  @RequestParam(required = false) String label,
                                  Authentication authentication,
                                  RedirectAttributes redirectAttributes) {
        User user = userService.getByUsername(authentication.getName());
        var log = studyPlannerService.logFocusSession(user, subjectId, focusMinutes, label);
        redirectAttributes.addFlashAttribute("successMsg",
                "Logged " + log.getFocusMinutes() + " min focus session (+15 XP earned)!");
        return "redirect:/future/planner";
    }
}
