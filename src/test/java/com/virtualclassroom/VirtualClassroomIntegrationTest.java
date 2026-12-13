package com.virtualclassroom;

import com.virtualclassroom.model.Quiz;
import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.repository.QuizRepository;
import com.virtualclassroom.repository.UserRepository;
import com.virtualclassroom.service.AssessmentService;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VirtualClassroomIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private AssessmentService assessmentService;

    @Autowired
    private ClassroomService classroomService;

    @Test
    void contextLoadsAndSeedDataPresent() {
        assertThat(userRepository.findByUsername("admin")).isPresent();
        assertThat(userRepository.findByUsername("rahul_k")).isPresent();
        assertThat(userRepository.findByUsername("prof_sharma")).isPresent();
        assertThat(classroomService.getAllSubjects()).isNotEmpty();
    }

    @Test
    void pendingStudentCannotLoginUntilAdminApproves() throws Exception {
        User created = userService.registerUser(
                "test_pending_stud", "pass1234", "Test Pending", "pending@edu.in",
                "9998887776", Role.STUDENT, Branch.COMP, AcademicYear.FE, null
        );

        // Login should fail while PENDING
        mockMvc.perform(formLogin("/login").user("test_pending_stud").password("pass1234"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/login?error=*"));

        // Approve user
        userService.approveUser(created.getId());

        // Login now succeeds
        mockMvc.perform(formLogin("/login").user("test_pending_stud").password("pass1234"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void studentCanAccessDashboardAndMaterialsButNotAdmin() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/materials"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/approvals"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminCanAccessAnalyticsAndApprovals() throws Exception {
        mockMvc.perform(get("/admin/approvals"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/analytics"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void studentCanAskDoubt() throws Exception {
        Long subjectId = classroomService.getAllSubjects().get(0).getId();

        mockMvc.perform(post("/doubts/ask")
                        .with(csrf())
                        .param("title", "How does AVL balancing work?")
                        .param("content", "Need help understanding LR vs RL rotations.")
                        .param("subjectId", String.valueOf(subjectId)))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void quizAutoGradingComputesExactScore() {
        Quiz quiz = quizRepository.findAll().get(0);
        User student = userService.getByUsername("rahul_k");

        var q0 = quiz.getQuestions().get(0);
        var q1 = quiz.getQuestions().get(1);
        var q2 = quiz.getQuestions().get(2);

        // Answer all 3 correctly (B, C, B)
        var attempt = assessmentService.submitQuiz(quiz.getId(), student, Map.of(
                "q_" + q0.getId(), q0.getCorrectOption(),
                "q_" + q1.getId(), q1.getCorrectOption(),
                "q_" + q2.getId(), q2.getCorrectOption()
        ));

        assertThat(attempt.getScore()).isEqualTo(attempt.getTotalMarks());
        assertThat(attempt.getPercentage()).isEqualTo(100);
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void allCorePagesRenderWithoutTemplateErrors() throws Exception {
        Long matId = classroomService.searchMaterials(null, null, null, null).get(0).getId();
        Long doubtId = classroomService.searchDoubts(null, null, null).get(0).getId();
        Long quizId = quizRepository.findAll().get(0).getId();
        Long assignId = assessmentService.getAllAssignments().get(0).getId();

        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/register")).andExpect(status().isOk());
        mockMvc.perform(get("/dashboard")).andExpect(status().isOk());
        mockMvc.perform(get("/profile")).andExpect(status().isOk());
        mockMvc.perform(get("/materials")).andExpect(status().isOk());
        mockMvc.perform(get("/materials/" + matId)).andExpect(status().isOk());
        mockMvc.perform(get("/doubts")).andExpect(status().isOk());
        mockMvc.perform(get("/doubts/" + doubtId)).andExpect(status().isOk());
        mockMvc.perform(get("/quizzes")).andExpect(status().isOk());
        mockMvc.perform(get("/quizzes/" + quizId)).andExpect(status().isOk());
        mockMvc.perform(get("/assignments")).andExpect(status().isOk());
        mockMvc.perform(get("/assignments/" + assignId)).andExpect(status().isOk());
        mockMvc.perform(get("/chat")).andExpect(status().isOk());
        mockMvc.perform(get("/announcements")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/approvals")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/users")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/subjects")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/analytics")).andExpect(status().isOk());
    }

    @Test
    void publicLandingPageRendersForGuests() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/fractal-bg.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/origin-button.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/js/sidebar-nav.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/css/app.css"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void studentCanUploadAndViewAvatar() throws Exception {
        MockMultipartFile png = new MockMultipartFile("avatar", "avatar.png", "image/png", new byte[]{1, 2, 3, 4});
        mockMvc.perform(multipart("/profile/avatar").file(png).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile"));

        Long userId = userService.getByUsername("rahul_k").getId();
        mockMvc.perform(get("/profile/avatar/" + userId))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "prof_sharma", roles = {"FACULTY"})
    void facultyCanAccessStudentRosterAnalyticsAndFilteredMaterials() throws Exception {
        mockMvc.perform(get("/faculty/students").param("branch", "COMP").param("year", "TE"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/faculty/analytics"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/materials").param("type", "VIDEO").param("year", "SE"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/approvals"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void studentBlockedFromFacultyRosterAndAnalytics() throws Exception {
        mockMvc.perform(get("/faculty/students"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/faculty/analytics"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "prof_sharma", roles = {"FACULTY"})
    void facultyCanExportGradesAndAttendanceCsv() throws Exception {
        mockMvc.perform(get("/faculty/export/grades.csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("virtual-classroom-grades.csv")))
                .andExpect(content().string(containsString("Student Name,Username,Branch,Year,Type,Subject,Title,Score,Max Marks,Percentage,Submitted At")));

        mockMvc.perform(get("/faculty/export/attendance.csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("virtual-classroom-attendance.csv")))
                .andExpect(content().string(containsString("Session Title,Subject,Scheduled At,Student Name,Username,Branch,Year,Joined At")));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminCanResetUserPasswordAndErrorPageRenders() throws Exception {
        User student = userService.getByUsername("priya_s");
        mockMvc.perform(post("/admin/users/" + student.getId() + "/reset-password")
                        .with(csrf())
                        .param("newPassword", "resetPass99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"));

        mockMvc.perform(formLogin("/login").user("priya_s").password("resetPass99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        // Restore seeded password cleanly
        userService.resetPassword(student.getId(), "student123");

        mockMvc.perform(get("/error")
                        .accept(MediaType.TEXT_HTML)
                        .requestAttr("jakarta.servlet.error.status_code", 404))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Page Not Found")));
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void studentCanSubmitAndAutoGradeCodingAssignment() throws Exception {
        var codingAssignment = assessmentService.getAllAssignments().stream()
                .filter(a -> a.isCodingAssignment())
                .findFirst()
                .orElseThrow();

        String workingJava = """
                import java.util.Scanner;
                public class Main {
                    public static void main(String[] args) {
                        Scanner sc = new Scanner(System.in);
                        int n = sc.hasNextInt() ? sc.nextInt() : 0;
                        long f = 1;
                        for (int i = 2; i <= n; i++) f *= i;
                        System.out.println(f);
                    }
                }
                """;

        mockMvc.perform(post("/assignments/" + codingAssignment.getId() + "/auto-grade")
                        .with(csrf())
                        .param("sourceCode", workingJava))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/assignments/" + codingAssignment.getId()));

        var student = userService.getByUsername("rahul_k");
        var submission = assessmentService.getStudentSubmission(codingAssignment.getId(), student.getId()).orElseThrow();
        assertThat(submission.getMarksObtained()).isEqualTo(codingAssignment.getMaxMarks());
        assertThat(submission.getFeedback()).contains("3/3 test cases passed");
    }
}
