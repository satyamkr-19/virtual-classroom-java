package com.virtualclassroom.controller;

import com.virtualclassroom.future.model.AttendanceRecord;
import com.virtualclassroom.future.repository.AttendanceRecordRepository;
import com.virtualclassroom.model.AssignmentSubmission;
import com.virtualclassroom.model.QuizAttempt;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.repository.AssignmentSubmissionRepository;
import com.virtualclassroom.repository.QuizAttemptRepository;
import com.virtualclassroom.service.AnalyticsService;
import com.virtualclassroom.service.UserService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

@Controller
@RequestMapping("/faculty")
@PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
public class FacultyController {

    private static final DateTimeFormatter CSV_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final UserService userService;
    private final AnalyticsService analyticsService;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final AttendanceRecordRepository attendanceRepository;

    public FacultyController(UserService userService,
                             AnalyticsService analyticsService,
                             QuizAttemptRepository quizAttemptRepository,
                             AssignmentSubmissionRepository submissionRepository,
                             AttendanceRecordRepository attendanceRepository) {
        this.userService = userService;
        this.analyticsService = analyticsService;
        this.quizAttemptRepository = quizAttemptRepository;
        this.submissionRepository = submissionRepository;
        this.attendanceRepository = attendanceRepository;
    }

    @GetMapping("/students")
    public String studentRoster(@RequestParam(required = false) Branch branch,
                                @RequestParam(required = false) AcademicYear year,
                                Model model) {
        model.addAttribute("students", userService.getApprovedStudentsFiltered(branch, year));
        model.addAttribute("branches", Branch.values());
        model.addAttribute("years", AcademicYear.values());
        model.addAttribute("selectedBranch", branch);
        model.addAttribute("selectedYear", year);
        return "faculty/students";
    }

    @GetMapping("/analytics")
    public String analytics(Model model) {
        model.addAttribute("summary", analyticsService.getPlatformSummary());
        return "admin/analytics";
    }

    @GetMapping("/export/grades.csv")
    public ResponseEntity<byte[]> exportGradesCsv() {
        StringBuilder csv = new StringBuilder();
        csv.append("Student Name,Username,Branch,Year,Type,Subject,Title,Score,Max Marks,Percentage,Submitted At\n");

        for (QuizAttempt qa : quizAttemptRepository.findAll()) {
            var st = qa.getStudent();
            csv.append(csvCell(st.getFullName())).append(',')
               .append(csvCell(st.getUsername())).append(',')
               .append(csvCell(st.getBranch() != null ? st.getBranch().name() : "")).append(',')
               .append(csvCell(st.getAcademicYear() != null ? st.getAcademicYear().name() : "")).append(',')
               .append("Quiz,")
               .append(csvCell(qa.getQuiz().getSubject().getCode())).append(',')
               .append(csvCell(qa.getQuiz().getTitle())).append(',')
               .append(qa.getScore()).append(',')
               .append(qa.getTotalMarks()).append(',')
               .append(qa.getPercentage()).append("%,")
               .append(csvCell(qa.getSubmittedAt().format(CSV_DT))).append('\n');
        }

        for (AssignmentSubmission sub : submissionRepository.findAll()) {
            var st = sub.getStudent();
            int max = sub.getAssignment().getMaxMarks();
            String score = sub.getMarksObtained() != null ? String.valueOf(sub.getMarksObtained()) : "Pending";
            String pct = (sub.getMarksObtained() != null && max > 0)
                    ? Math.round((sub.getMarksObtained() * 100.0) / max) + "%" : "Pending";
            csv.append(csvCell(st.getFullName())).append(',')
               .append(csvCell(st.getUsername())).append(',')
               .append(csvCell(st.getBranch() != null ? st.getBranch().name() : "")).append(',')
               .append(csvCell(st.getAcademicYear() != null ? st.getAcademicYear().name() : "")).append(',')
               .append("Assignment,")
               .append(csvCell(sub.getAssignment().getSubject().getCode())).append(',')
               .append(csvCell(sub.getAssignment().getTitle())).append(',')
               .append(csvCell(score)).append(',')
               .append(max).append(',')
               .append(csvCell(pct)).append(',')
               .append(csvCell(sub.getSubmittedAt().format(CSV_DT))).append('\n');
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"virtual-classroom-grades.csv\"")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/export/attendance.csv")
    public ResponseEntity<byte[]> exportAttendanceCsv() {
        StringBuilder csv = new StringBuilder();
        csv.append("Session Title,Subject,Scheduled At,Student Name,Username,Branch,Year,Joined At\n");

        for (AttendanceRecord ar : attendanceRepository.findAll()) {
            var st = ar.getStudent();
            var ses = ar.getSession();
            csv.append(csvCell(ses.getTitle())).append(',')
               .append(csvCell(ses.getSubject().getCode())).append(',')
               .append(csvCell(ses.getScheduledAt().format(CSV_DT))).append(',')
               .append(csvCell(st.getFullName())).append(',')
               .append(csvCell(st.getUsername())).append(',')
               .append(csvCell(st.getBranch() != null ? st.getBranch().name() : "")).append(',')
               .append(csvCell(st.getAcademicYear() != null ? st.getAcademicYear().name() : "")).append(',')
               .append(csvCell(ar.getJoinedAt().format(CSV_DT))).append('\n');
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"virtual-classroom-attendance.csv\"")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private String csvCell(String val) {
        if (val == null) return "\"\"";
        return "\"" + val.replace("\"", "\"\"") + "\"";
    }
}
