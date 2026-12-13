package com.virtualclassroom;

import com.virtualclassroom.future.repository.LiveSessionRepository;
import com.virtualclassroom.future.service.AiStudyService;
import com.virtualclassroom.future.service.CodeLabService;
import com.virtualclassroom.future.service.GamificationService;
import com.virtualclassroom.future.service.StudyPlannerService;
import com.virtualclassroom.repository.QuizRepository;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FutureFeaturesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AiStudyService aiStudyService;

    @Autowired
    private CodeLabService codeLabService;

    @Autowired
    private ClassroomService classroomService;

    @Autowired
    private UserService userService;

    @Autowired
    private QuizRepository quizRepository;

    @Autowired
    private LiveSessionRepository liveSessionRepository;

    @Autowired
    private GamificationService gamificationService;

    @Autowired
    private StudyPlannerService studyPlannerService;

    @Test
    void pwaAndPublicHealthWorkWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/future-pwa/manifest.json"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Virtual Classroom 2027")));
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void allFutureViewsAndRestEndpointsWorkForStudent() throws Exception {
        Long quizId = quizRepository.findAll().get(0).getId();
        Long sessionId = liveSessionRepository.findAll().get(0).getId();

        mockMvc.perform(get("/future")).andExpect(status().isOk());
        mockMvc.perform(get("/future/ai").param("doubtPrompt", "Explain B+ Tree")).andExpect(status().isOk());
        mockMvc.perform(get("/future/live")).andExpect(status().isOk());
        mockMvc.perform(get("/future/whiteboard")).andExpect(status().isOk());
        mockMvc.perform(get("/future/codelab")).andExpect(status().isOk());
        mockMvc.perform(get("/future/gamification")).andExpect(status().isOk());
        mockMvc.perform(get("/future/exam/" + quizId)).andExpect(status().isOk());

        mockMvc.perform(post("/future/live/" + sessionId + "/join").with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/future/calendar.ics"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BEGIN:VCALENDAR")));

        mockMvc.perform(get("/api/v1/subjects")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/leaderboard")).andExpect(status().isOk());
    }

    @Test
    void aiSummarizerAndCodeLabWorkEndToEnd() {
        Long materialId = classroomService.searchMaterials(null, null, null, null).get(0).getId();
        var summary = aiStudyService.generateSummaryAndFlashcards(materialId);
        assertThat(summary.keyPoints()).isNotEmpty();
        assertThat(summary.flashcards()).isNotEmpty();

        var faculty = userService.getByUsername("prof_sharma");
        var draftQuiz = aiStudyService.generateDraftQuizFromMaterial(materialId, faculty);
        assertThat(draftQuiz.getQuestions()).isNotEmpty();

        var student = userService.getByUsername("rahul_k");
        var okRun = codeLabService.compileAndRunJava(student, "Hello 2027", """
                public class Main {
                    public static void main(String[] args) {
                        System.out.println("Hello 2027!");
                    }
                }
                """);
        assertThat(okRun.isSuccess()).isTrue();
        assertThat(okRun.getOutput()).contains("Hello 2027!");

        var blockedRun = codeLabService.compileAndRunJava(student, "Unsafe", """
                public class Main {
                    public static void main(String[] args) { System.exit(0); }
                }
                """);
        assertThat(blockedRun.isSuccess()).isFalse();
        assertThat(blockedRun.getOutput()).contains("Blocked");
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void chatbotAnswersAndPersistsConversationHistory() throws Exception {
        mockMvc.perform(get("/js/chatbot.js"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/chatbot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Upcoming deadlines\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(containsString("Upcoming Assignments")))
                .andExpect(jsonPath("$.mode").value("LOCAL"));

        mockMvc.perform(post("/api/v1/chatbot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"My XP and progress\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(containsString("Level")));

        mockMvc.perform(get("/api/v1/chatbot/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(4));

        mockMvc.perform(delete("/api/v1/chatbot/history").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cleared").value(true));

        mockMvc.perform(get("/api/v1/chatbot/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(0));

        mockMvc.perform(get("/api/v1/chatbot/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeMode").value("LOCAL"))
                .andExpect(jsonPath("$.preferredProvider").value("AUTO"));

        mockMvc.perform(post("/api/v1/chatbot/config")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"LOCAL\"}"))
                .andExpect(status().isForbidden());

        // Regression checks: 'explain' & 'complexity' must NOT hijack to 'xp' progress summary
        mockMvc.perform(post("/api/v1/chatbot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Explain B+ Trees\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(containsString("B+ Tree")))
                .andExpect(jsonPath("$.reply").value(not(containsString("Your Progress Summary"))));

        mockMvc.perform(post("/api/v1/chatbot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"What is time complexity?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(containsString("Asymptotic Time & Space Complexity")))
                .andExpect(jsonPath("$.reply").value(not(containsString("Your Progress Summary"))));

        mockMvc.perform(post("/api/v1/chatbot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"calculate 2^10 + 24\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(containsString("1048")));

        mockMvc.perform(post("/api/v1/chatbot")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"What is today's date?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(containsString("Current Server Date & Time")));

        // Real-time SSE streaming check
        var streamResult = mockMvc.perform(post("/api/v1/chatbot/stream")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Explain Merge Sort vs Quick Sort\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(streamResult))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Merge Sort")))
                .andExpect(content().string(containsString("\"done\":true")));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminCanViewAndConfigureLiveChatbotProvider() throws Exception {
        mockMvc.perform(get("/future/ai"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/chatbot/config")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"LOCAL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredProvider").value("LOCAL"))
                .andExpect(jsonPath("$.activeMode").value("LOCAL"));

        mockMvc.perform(post("/future/ai/chatbot-config")
                        .with(csrf())
                        .param("provider", "AUTO"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/future/ai"));
    }

    @Test
    @WithMockUser(username = "rahul_k", roles = {"STUDENT"})
    void studentCanDownloadPdfCertificateAndUseFocusPlanner() throws Exception {
        byte[] pdfBytes = mockMvc.perform(get("/future/certificate.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        String pdfText = new String(pdfBytes, java.nio.charset.StandardCharsets.US_ASCII);
        assertThat(pdfText).startsWith("%PDF-1.4");
        assertThat(pdfText).contains("Rahul Kulkarni");

        var rahul = userService.getByUsername("rahul_k");
        mockMvc.perform(get("/future/transcript/" + rahul.getId() + ".pdf"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/future/planner"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pomodoro Focus Timer")));

        mockMvc.perform(post("/future/planner/tasks/add")
                        .with(csrf())
                        .param("title", "Solve 5 AVL rotation exercises"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/future/planner"));

        var tasks = studyPlannerService.getOrSeedTasksForUser(rahul);
        var addedTask = tasks.stream()
                .filter(t -> t.getTitle().contains("AVL rotation"))
                .findFirst()
                .orElseThrow();

        mockMvc.perform(post("/future/planner/tasks/" + addedTask.getId() + "/toggle")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/future/planner"));

        assertThat(studyPlannerService.getOrSeedTasksForUser(rahul).stream()
                .filter(t -> t.getId().equals(addedTask.getId()))
                .findFirst().orElseThrow().isCompleted()).isTrue();

        mockMvc.perform(post("/future/planner/focus/log")
                        .with(csrf())
                        .param("focusMinutes", "25")
                        .param("label", "Deep DSA Review"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/future/planner"));

        var profile = gamificationService.getStudentProfile(rahul);
        assertThat(profile.totalFocusMinutes()).isGreaterThanOrEqualTo(25);
        assertThat(profile.badges()).contains("Deep Focus Scholar");
    }
}
