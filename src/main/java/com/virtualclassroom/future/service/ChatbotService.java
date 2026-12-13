package com.virtualclassroom.future.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualclassroom.future.model.ChatbotMessage;
import com.virtualclassroom.future.model.LiveSession;
import com.virtualclassroom.future.repository.ChatbotMessageRepository;
import com.virtualclassroom.future.repository.LiveSessionRepository;
import com.virtualclassroom.model.*;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.service.AnalyticsService;
import com.virtualclassroom.service.AssessmentService;
import com.virtualclassroom.service.ClassroomService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChatbotService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd MMM HH:mm");

    private final ChatbotMessageRepository chatRepo;
    private final AiStudyService aiStudyService;
    private final AssessmentService assessmentService;
    private final ClassroomService classroomService;
    private final GamificationService gamificationService;
    private final AnalyticsService analyticsService;
    private final LiveSessionRepository liveSessionRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${GEMINI_API_KEY:}")
    private volatile String geminiApiKey;

    @Value("${OPENAI_API_KEY:}")
    private volatile String openAiApiKey;

    @Value("${OPENROUTER_API_KEY:}")
    private volatile String openRouterApiKey;

    @Value("${OPENROUTER_MODEL:google/gemini-2.0-flash-exp:free}")
    private volatile String openRouterModel;

    @Value("${OLLAMA_MODEL:}")
    private volatile String ollamaModel;

    @Value("${OLLAMA_URL:http://localhost:11434/api/chat}")
    private volatile String ollamaUrl;

    @Value("${vc.chatbot.web-lookup.enabled:true}")
    private volatile boolean webLookupEnabled;

    private volatile String preferredProvider = "AUTO";

    public ChatbotService(ChatbotMessageRepository chatRepo,
                          AiStudyService aiStudyService,
                          AssessmentService assessmentService,
                          ClassroomService classroomService,
                          GamificationService gamificationService,
                          AnalyticsService analyticsService,
                          LiveSessionRepository liveSessionRepository,
                          ObjectMapper objectMapper) {
        this.chatRepo = chatRepo;
        this.aiStudyService = aiStudyService;
        this.assessmentService = assessmentService;
        this.classroomService = classroomService;
        this.gamificationService = gamificationService;
        this.analyticsService = analyticsService;
        this.liveSessionRepository = liveSessionRepository;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public List<ChatbotMessage> getHistory(Long userId) {
        return chatRepo.findTop30ByUserIdOrderByCreatedAtAsc(userId);
    }

    @Transactional
    public void clearHistory(Long userId) {
        chatRepo.deleteByUserId(userId);
    }

    public String getActiveMode() {
        String pref = preferredProvider == null ? "AUTO" : preferredProvider;
        return switch (pref) {
            case "LOCAL" -> "LOCAL";
            case "LIVE_WEB" -> webLookupEnabled ? "LIVE_WEB" : "LOCAL";
            case "GEMINI" -> hasText(geminiApiKey) ? "GEMINI" : (webLookupEnabled ? "LIVE_WEB" : "LOCAL");
            case "OPENAI" -> hasText(openAiApiKey) ? "OPENAI" : (webLookupEnabled ? "LIVE_WEB" : "LOCAL");
            case "OPENROUTER" -> hasText(openRouterApiKey) ? "OPENROUTER" : (webLookupEnabled ? "LIVE_WEB" : "LOCAL");
            case "OLLAMA" -> hasText(ollamaModel) ? "OLLAMA" : (webLookupEnabled ? "LIVE_WEB" : "LOCAL");
            default -> {
                if (hasText(geminiApiKey)) yield "GEMINI";
                if (hasText(openAiApiKey)) yield "OPENAI";
                if (hasText(openRouterApiKey)) yield "OPENROUTER";
                if (hasText(ollamaModel)) yield "OLLAMA";
                yield webLookupEnabled ? "LIVE_WEB" : "LOCAL";
            }
        };
    }

    public synchronized void configureProvider(String provider, String apiKey, String model, String customOllamaUrl) {
        String norm = provider == null || provider.isBlank() ? "AUTO" : provider.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("AUTO", "LOCAL", "LIVE_WEB", "GEMINI", "OPENAI", "OPENROUTER", "OLLAMA").contains(norm)) {
            throw new IllegalArgumentException("Unsupported provider: " + norm);
        }
        if ("GEMINI".equals(norm) && hasText(apiKey)) {
            this.geminiApiKey = apiKey.trim();
        } else if ("OPENAI".equals(norm) && hasText(apiKey)) {
            this.openAiApiKey = apiKey.trim();
        } else if ("OPENROUTER".equals(norm)) {
            if (hasText(apiKey)) {
                this.openRouterApiKey = apiKey.trim();
            }
            if (hasText(model)) {
                this.openRouterModel = model.trim();
            }
        } else if ("OLLAMA".equals(norm)) {
            if (hasText(model)) {
                this.ollamaModel = model.trim();
            }
            if (hasText(customOllamaUrl)) {
                this.ollamaUrl = customOllamaUrl.trim();
            }
        }
        this.preferredProvider = norm;
    }

    public Map<String, Object> getStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("activeMode", getActiveMode());
        status.put("preferredProvider", preferredProvider);
        status.put("geminiConfigured", hasText(geminiApiKey));
        status.put("openaiConfigured", hasText(openAiApiKey));
        status.put("openrouterConfigured", hasText(openRouterApiKey));
        status.put("openrouterModel", hasText(openRouterModel) ? openRouterModel : "google/gemini-2.0-flash-exp:free");
        status.put("ollamaConfigured", hasText(ollamaModel));
        status.put("ollamaModel", hasText(ollamaModel) ? ollamaModel : "");
        status.put("ollamaUrl", hasText(ollamaUrl) ? ollamaUrl : "http://localhost:11434/api/chat");
        status.put("webLookupEnabled", webLookupEnabled);
        return status;
    }

    @Transactional
    public ChatbotMessage reply(User user, String rawMessage, Long subjectId) {
        String clean = rawMessage == null ? "" : rawMessage.trim();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty.");
        }
        if (clean.length() > 1000) {
            clean = clean.substring(0, 1000);
        }

        chatRepo.save(new ChatbotMessage(user, "USER", clean, "USER"));

        List<ChatbotMessage> recentHistory = chatRepo.findTop30ByUserIdOrderByCreatedAtAsc(user.getId());
        String context = buildClassroomContext(user, clean, subjectId);

        String targetMode = getActiveMode();
        String mode = "LOCAL";
        String answer = null;

        switch (targetMode) {
            case "GEMINI" -> {
                answer = callGemini(clean, context, recentHistory);
                if (answer != null) mode = "GEMINI";
            }
            case "OPENAI" -> {
                answer = callOpenAi(clean, context, recentHistory);
                if (answer != null) mode = "OPENAI";
            }
            case "OPENROUTER" -> {
                answer = callOpenRouter(clean, context, recentHistory);
                if (answer != null) mode = "OPENROUTER";
            }
            case "OLLAMA" -> {
                answer = callOllama(clean, context, recentHistory);
                if (answer != null) mode = "OLLAMA";
            }
            default -> {
                // LIVE_WEB and LOCAL handled cleanly below
            }
        }

        if (answer == null) {
            LocalAnswer localAnswer = buildSmartFallbackReply(user, clean, subjectId, !"LOCAL".equals(preferredProvider));
            answer = localAnswer.text();
            mode = localAnswer.mode();
        }

        return chatRepo.save(new ChatbotMessage(user, "BOT", answer, mode));
    }

    public String answerWorkbenchDoubt(String query, Long subjectId) {
        String clean = query == null ? "" : query.trim();
        if (clean.isEmpty()) {
            return "";
        }
        String targetMode = getActiveMode();
        String answer = switch (targetMode) {
            case "GEMINI" -> callGemini(clean, aiStudyService.answerDoubtFromKnowledgeBase(clean, subjectId), List.of());
            case "OPENAI" -> callOpenAi(clean, aiStudyService.answerDoubtFromKnowledgeBase(clean, subjectId), List.of());
            case "OPENROUTER" -> callOpenRouter(clean, aiStudyService.answerDoubtFromKnowledgeBase(clean, subjectId), List.of());
            case "OLLAMA" -> callOllama(clean, aiStudyService.answerDoubtFromKnowledgeBase(clean, subjectId), List.of());
            default -> null;
        };
        if (answer != null) {
            return answer;
        }
        return answerAcademicOrCourseQuery(clean, subjectId, webLookupEnabled).text();
    }

    private LocalAnswer buildSmartFallbackReply(User user, String query, Long subjectId, boolean allowLiveWeb) {
        String q = query.toLowerCase(Locale.ROOT).trim();

        // 1. Live Date / Time queries
        if (hasKeyword(q, "today's date", "todays date", "current date", "what date is it", "what day is today", "current time", "what time is it")) {
            ZonedDateTime now = ZonedDateTime.now();
            return new LocalAnswer(
                    "Current Server Date & Time:\n"
                            + "• Date: " + now.format(DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy")) + "\n"
                            + "• Time: " + now.format(DateTimeFormatter.ofPattern("hh:mm:ss a z")),
                    "LOCAL"
            );
        }

        // 2. Live math / expression calculation
        String mathResult = tryEvaluateMath(q);
        if (mathResult != null) {
            return new LocalAnswer(mathResult, "LOCAL");
        }

        // 3. Greetings / Capabilities
        if (q.matches("^(hi|hello|hey|hii|hola|namaste|good morning|good afternoon|good evening|help|what can you do|who are you)[!?. ]*$")) {
            return new LocalAnswer(
                    "Hi " + user.getFullName() + "! I am your Virtual Classroom AI Tutor.\n\n"
                            + "Ask me anything in real time:\n"
                            + "• Any general or technical topic (e.g., \"Explain Quantum Computing\", \"Who invented Java?\", \"What is Dijkstra's algorithm?\", \"Explain B+ Trees\")\n"
                            + "• Live deadlines (\"Upcoming deadlines\") & Live classes (\"Live classes\")\n"
                            + "• Study materials & notices (\"Show study materials\", \"Latest announcements\")\n"
                            + "• Your XP & quizzes (\"My XP and progress\", \"Available quizzes\")\n"
                            + "• Date, time, and math (\"calculate 2^10 + 24\")",
                    "LOCAL"
            );
        }

        // 4. Deadlines & Assignments (word-boundary matched)
        if (hasKeyword(q, "deadline", "deadlines", "assignment", "assignments", "homework", "due date", "due dates", "submit assignment")) {
            List<Assignment> assignments = assessmentService.getAllAssignments();
            if (assignments.isEmpty()) {
                return new LocalAnswer("There are no assignments posted right now.", "LOCAL");
            }
            StringBuilder sb = new StringBuilder("Upcoming Assignments:\n");
            assignments.stream().limit(5).forEach(a -> sb.append("• [")
                    .append(a.getSubject().getCode()).append("] ")
                    .append(a.getTitle())
                    .append(" — Due: ").append(a.getDueDate() != null ? a.getDueDate() : "Open")
                    .append(" (Max ").append(a.getMaxMarks()).append(" marks)\n"));
            sb.append("\nOpen Assignments in the sidebar to submit or view feedback.");
            return new LocalAnswer(sb.toString(), "LOCAL");
        }

        // 5. Live Classes & Attendance
        if (hasKeyword(q, "live class", "live classes", "live session", "live sessions", "attendance", "video call", "jitsi", "upcoming class")) {
            List<LiveSession> sessions = liveSessionRepository.findAllByOrderByScheduledAtDesc();
            if (sessions.isEmpty()) {
                return new LocalAnswer("No live classroom sessions are scheduled yet. Check 2027 Lab -> Live Classes.", "LOCAL");
            }
            StringBuilder sb = new StringBuilder("Scheduled Live Classes:\n");
            sessions.stream().limit(4).forEach(s -> sb.append("• [")
                    .append(s.getSubject().getCode()).append("] ")
                    .append(s.getTitle())
                    .append(" — ").append(s.getScheduledAt().format(DT_FMT))
                    .append(" (").append(s.getDurationMinutes()).append(" min)\n"));
            sb.append("\nJoin from 2027 Lab -> Live Classes to mark attendance automatically.");
            return new LocalAnswer(sb.toString(), "LOCAL");
        }

        // 6. Announcements / Notices
        if (hasKeyword(q, "announcement", "announcements", "notice", "notices", "campus news")) {
            List<Announcement> announcements = classroomService.getAllAnnouncements();
            if (announcements.isEmpty()) {
                return new LocalAnswer("No announcements have been posted yet.", "LOCAL");
            }
            StringBuilder sb = new StringBuilder("Latest Classroom Announcements:\n");
            announcements.stream().limit(4).forEach(a -> sb.append("• ")
                    .append(a.isPinned() ? "[Pinned] " : "")
                    .append(a.getTitle()).append(" — ").append(a.getContent()).append("\n"));
            return new LocalAnswer(sb.toString(), "LOCAL");
        }

        // 7. Study Materials / Subjects lookup
        if (hasKeyword(q, "study material", "study materials", "my materials", "show materials", "uploaded notes", "subjects", "syllabus")) {
            List<StudyMaterial> materials = classroomService.searchMaterials(subjectId, null, null, null);
            List<Subject> subjects = classroomService.getAllSubjects();
            StringBuilder sb = new StringBuilder("Live Classroom Resources:\n");
            if (!materials.isEmpty()) {
                materials.stream().limit(6).forEach(m -> sb.append("• [").append(m.getSubject().getCode()).append("] ")
                        .append(m.getTitle()).append(" (").append(m.getType()).append(")\n"));
            } else {
                sb.append("• No study materials uploaded yet.\n");
            }
            if (!subjects.isEmpty()) {
                sb.append("\nActive Subjects: ");
                sb.append(subjects.stream().limit(6).map(s -> s.getCode() + " (" + s.getName() + ")").reduce((a, b) -> a + ", " + b).orElse(""));
            }
            return new LocalAnswer(sb.toString(), "LOCAL");
        }

        // 8. Student XP, Badges & Progress
        if (hasKeyword(q, "xp", "my progress", "progress summary", "my level", "badge", "badges", "leaderboard", "recommended materials", "weak topics")) {
            if (user.getRole() != Role.STUDENT) {
                Map<String, Object> summary = analyticsService.getPlatformSummary();
                return new LocalAnswer(
                        "Platform Snapshot:\n"
                                + "• Approved Students: " + summary.get("totalStudents") + "\n"
                                + "• Approved Faculty: " + summary.get("totalFaculty") + "\n"
                                + "• Pending Signups: " + ((long) summary.get("pendingStudents") + (long) summary.get("pendingFaculty")) + "\n"
                                + "• Doubts Resolved: " + summary.get("resolvedDoubts") + " / " + summary.get("totalDoubts") + "\n"
                                + "• Average Quiz Score: " + summary.get("avgQuizScore") + "%",
                        "LOCAL"
                );
            }
            var profile = gamificationService.getStudentProfile(user);
            List<StudyMaterial> recs = gamificationService.getRecommendedMaterials(user);
            StringBuilder sb = new StringBuilder();
            sb.append("Your Progress Summary:\n")
              .append("• Level ").append(profile.level()).append(" (").append(profile.xp()).append(" XP)\n")
              .append("• Materials Completed: ").append(profile.materialsCompleted()).append("\n")
              .append("• Quizzes Taken: ").append(profile.quizzesTaken())
              .append(" (Avg: ").append(profile.avgQuizScore()).append("%)\n")
              .append("• Badges: ").append(profile.badges().isEmpty() ? "None yet" : String.join(", ", profile.badges())).append("\n");
            if (!recs.isEmpty()) {
                sb.append("\nRecommended Next Study Materials:\n");
                recs.stream().limit(3).forEach(m -> sb.append("• [").append(m.getSubject().getCode()).append("] ")
                        .append(m.getTitle()).append("\n"));
            }
            return new LocalAnswer(sb.toString(), "LOCAL");
        }

        // 9. Quizzes & Exam Scores
        if (hasKeyword(q, "quiz", "quizzes", "mcq", "mcqs", "mock test", "timed exam", "my score", "my scores", "my marks")) {
            List<Quiz> quizzes = assessmentService.getQuizzesForUser(user);
            StringBuilder sb = new StringBuilder("Available Quizzes:\n");
            quizzes.stream().limit(5).forEach(qz -> sb.append("• [")
                    .append(qz.getSubject().getCode()).append("] ")
                    .append(qz.getTitle())
                    .append(" (").append(qz.getQuestions().size()).append(" Qs, ")
                    .append(qz.getTimeLimitMinutes()).append(" min)\n"));
            if (user.getRole() == Role.STUDENT) {
                List<QuizAttempt> attempts = assessmentService.getStudentAttempts(user.getId());
                if (!attempts.isEmpty()) {
                    sb.append("\nYour Latest Attempt: ").append(attempts.get(0).getQuiz().getTitle())
                      .append(" — ").append(attempts.get(0).getScore()).append("/")
                      .append(attempts.get(0).getTotalMarks()).append(" (")
                      .append(attempts.get(0).getPercentage()).append("%)");
                }
            }
            return new LocalAnswer(sb.toString(), "LOCAL");
        }

        // 10. Admin / Analytics Overview
        if (hasKeyword(q, "pending approval", "pending approvals", "analytics", "student count", "faculty count", "platform stats")) {
            Map<String, Object> summary = analyticsService.getPlatformSummary();
            return new LocalAnswer(
                    "Classroom Overview:\n"
                            + "• Students: " + summary.get("totalStudents") + " (Pending: " + summary.get("pendingStudents") + ")\n"
                            + "• Faculty: " + summary.get("totalFaculty") + " (Pending: " + summary.get("pendingFaculty") + ")\n"
                            + "• Materials: " + summary.get("totalMaterials") + "\n"
                            + "• Open Doubts: " + summary.get("openDoubts"),
                    "LOCAL"
            );
        }

        // 11. Real Academic Concept Tutor + Live Web Knowledge + Course Grounding
        return answerAcademicOrCourseQuery(query, subjectId, allowLiveWeb);
    }

    private LocalAnswer answerAcademicOrCourseQuery(String query, Long subjectId, boolean allowLiveWeb) {
        String q = query.toLowerCase(Locale.ROOT);
        boolean factualWorldQuery = isFactualWorldQuery(q);

        String conceptAnswer = factualWorldQuery ? null : lookupConceptGuide(q);
        AiStudyService.CourseMatches matches = aiStudyService.findCourseMatches(query, subjectId);

        StringBuilder sb = new StringBuilder();
        if (conceptAnswer != null) {
            sb.append(conceptAnswer);
        }

        if (!matches.solvedDoubts().isEmpty() || !matches.materialHighlights().isEmpty()) {
            if (!sb.isEmpty()) sb.append("\n\n");
            sb.append("Matched in Your Virtual Classroom:\n");
            matches.solvedDoubts().forEach(d -> sb.append("• ").append(d).append("\n"));
            matches.materialHighlights().forEach(m -> sb.append("• ").append(m).append("\n"));
        }

        // Query live web encyclopedic / instant-answer API whenever local concepts/notes don't cover the question
        if (conceptAnswer == null && allowLiveWeb && webLookupEnabled) {
            String webAnswer = lookupLiveWebAnswer(query);
            if (hasText(webAnswer)) {
                if (!sb.isEmpty()) {
                    return new LocalAnswer(webAnswer + "\n\n" + sb.toString().trim(), "LIVE_WEB");
                }
                return new LocalAnswer(webAnswer, "LIVE_WEB");
            }
        }

        if (!sb.isEmpty()) {
            return new LocalAnswer(sb.toString().trim(), "LOCAL");
        }

        List<Subject> subjects = classroomService.getAllSubjects();
        String subjectList = subjects.isEmpty() ? "your branch subjects"
                : subjects.stream().limit(4).map(s -> s.getCode() + " (" + s.getName() + ")").reduce((a, b) -> a + ", " + b).orElse("your subjects");

        return new LocalAnswer(
                "Could not find an exact offline or web match for \"" + query + "\".\n\n"
                        + "• Try rephrasing with key topic terms (e.g., \"Explain Dijkstra's algorithm\" or \"Who invented Java?\").\n"
                        + "• Current Classroom Subjects: " + subjectList + "\n"
                        + "• Tip: An Admin can also add a Gemini, OpenAI, OpenRouter, or Ollama key under 2027 Lab -> AI Study Workbench for full LLM reasoning.",
                "LOCAL"
        );
    }

    private boolean isFactualWorldQuery(String q) {
        return q.startsWith("who ") || q.startsWith("when ") || q.startsWith("where ")
                || hasKeyword(q, "who invented", "who discovered", "who created", "who founded",
                "capital of", "population of", "president of", "prime minister");
    }

    private String lookupConceptGuide(String q) {
        if (hasKeyword(q, "b+ tree", "b+ trees", "b-tree", "b tree", "b trees", "b+tree")) {
            return """
                    B-Tree vs B+ Tree (DBMS & Indexing):
                    • B-Tree: Stores keys and record pointers in both internal and leaf nodes. Searching can stop early at an internal node, making point lookups fast, though range scans require jumping up and down levels.
                    • B+ Tree: Stores data pointers ONLY in leaf nodes; internal nodes hold routing keys only (giving higher fan-out and fewer disk reads). All leaf nodes are linked in a doubly-linked list, making range queries (`BETWEEN`, `ORDER BY`) much faster.
                    • Complexity: Search, insert, and delete are O(log n) with shallow height due to high branching factor.""";
        }
        if (hasKeyword(q, "merge sort", "quicksort", "quick sort", "sorting", "sort")) {
            return """
                    Merge Sort vs Quick Sort:
                    • Merge Sort: Divide-and-conquer, always splits in half. Time complexity is guaranteed O(n log n) in best, average, and worst cases, and it is stable, but requires O(n) extra memory for merging.
                    • Quick Sort: Partitions around a pivot in-place (O(log n) stack space). Average time is O(n log n) and typically fastest in practice due to cache locality; worst case is O(n^2) if pivots are poorly chosen (avoided with randomized or median-of-three pivot).""";
        }
        if (hasKeyword(q, "binary search", "bst", "binary search tree", "binary tree", "avl", "tree traversal", "dfs", "bfs")) {
            if (hasKeyword(q, "bfs", "dfs", "breadth first", "depth first", "graph")) {
                return """
                        BFS vs DFS (Graph & Tree Traversals):
                        • BFS (Breadth-First Search): Uses a Queue (`ArrayDeque`). Visits nodes level by level and guarantees the shortest path in unweighted graphs. Time: O(V + E), Space: O(V).
                        • DFS (Depth-First Search): Uses Recursion or a Stack. Explores as deep as possible before backtracking; ideal for cycle detection, topological sort, and connected components. Time: O(V + E).""";
            }
            return """
                    Trees & Binary Search:
                    • Binary Search (on sorted array): Halves search space each step in O(log n) time and O(1) iterative space.
                    • Binary Search Tree (BST): Left subtree keys < root < right subtree keys. Search/insert/delete average O(log n), or O(h) where h is tree height. Self-balancing trees (AVL / Red-Black) guarantee h = O(log n).
                    • Traversals: Inorder (Left-Root-Right -> sorted for BST), Preorder, Postorder, and Level-order (Queue).""";
        }
        if (hasKeyword(q, "big o", "time complexity", "space complexity", "asymptotic", "complexity")) {
            return """
                    Asymptotic Time & Space Complexity (Big-O):
                    • O(1): Constant (HashMap lookup, array index access)
                    • O(log n): Logarithmic (Binary Search, balanced BST)
                    • O(n): Linear (Single array scan, two pointers)
                    • O(n log n): Linearithmic (Merge Sort, Heap Sort, Arrays.sort for objects)
                    • O(n^2): Quadratic (Nested loops, Bubble/Insertion Sort worst case)
                    Always express growth rate as input size n -> infinity while dropping constant factors.""";
        }
        if (hasKeyword(q, "stack", "queue", "linked list", "hashmap", "hash map", "hashing", "collections")) {
            return """
                    Core Data Structures:
                    • Stack (LIFO): Push/Pop/Peek in O(1); used in recursion, undo history, expression evaluation (`ArrayDeque` in Java).
                    • Queue (FIFO): Enqueue/Dequeue in O(1); used in BFS, task scheduling, buffers.
                    • Linked List: O(1) insert/delete at known pointer, O(n) random access.
                    • HashMap / Hashing: Average O(1) get/put via hash buckets (Java 8+ turns high-collision buckets into balanced Red-Black trees for O(log n) worst-case lookup).""";
        }
        if (hasKeyword(q, "dynamic programming", "dp", "memoization", "tabulation", "knapsack")) {
            return """
                    Dynamic Programming (DP):
                    DP solves problems with two properties:
                    1) Overlapping Subproblems — the same subproblem is solved repeatedly.
                    2) Optimal Substructure — optimal solution builds from optimal solutions of subproblems.
                    • Memoization (Top-Down): Recursive function + cache map/array.
                    • Tabulation (Bottom-Up): Iterative table filling from base cases outward (often allows O(1)/O(n) space optimization).""";
        }
        if (hasKeyword(q, "oop", "oops", "polymorphism", "inheritance", "encapsulation", "abstraction", "interface", "abstract class")) {
            return """
                    Object-Oriented Programming (Java 21):
                    1) Encapsulation: Bundle fields + methods cleanly with `private` state and validated accessors.
                    2) Abstraction: Expose behavior contracts (`interface` / `abstract class`) while hiding implementation details.
                    3) Inheritance: Reuse/extend base behavior (`extends`), favoring composition when possible.
                    4) Polymorphism: Compile-time (method overloading) and runtime (method overriding via dynamic dispatch).
                    Tip: Interfaces support multiple inheritance of types and default methods; abstract classes can hold shared instance state & constructors.""";
        }
        if (hasKeyword(q, "thread", "threads", "multithreading", "concurrency", "synchronized", "virtual threads", "deadlock", "executor")) {
            if (hasKeyword(q, "deadlock", "banker", "starvation", "mutex", "semaphore")) {
                return """
                        Deadlock & Synchronization (OS / Java):
                        A deadlock occurs when all 4 Coffman conditions hold simultaneously:
                        1) Mutual Exclusion  2) Hold & Wait  3) No Preemption  4) Circular Wait.
                        • Prevention: Enforce a global lock ordering (breaks Circular Wait) or acquire locks with timeouts (`tryLock`).
                        • Avoidance: Banker's Algorithm checks for a safe execution sequence before granting resources.""";
            }
            return """
                    Java Multithreading & Concurrency:
                    • Create work via `Runnable` / `Callable` submitted to an `ExecutorService`.
                    • Java 21 introduced Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`), allowing lightweight I/O concurrency without OS thread exhaustion.
                    • Guard shared mutable state using `synchronized`, `ReentrantLock`, or lock-free atomics (`AtomicInteger`, `ConcurrentHashMap`).""";
        }
        if (hasKeyword(q, "java", "stream", "streams", "lambda", "spring", "spring boot", "rest api", "rest")) {
            return """
                    Modern Java 21 & Spring Boot Essentials:
                    • Java 21 features: `record` classes for immutable DTOs, switch pattern matching, text blocks (`\"\"\"`), and `Stream` pipelines (`list.stream().filter(...).map(...).toList()`).
                    • Spring Boot layered architecture:
                      - `@Controller` / `@RestController`: handles HTTP routing & validation.
                      - `@Service`: business logic & `@Transactional` boundaries.
                      - `@Repository` (Spring Data JPA): type-safe DB queries without raw JDBC boilerplate.""";
        }
        if (hasKeyword(q, "normalization", "bcnf", "1nf", "2nf", "3nf", "dbms", "acid", "sql", "join", "joins", "transaction")) {
            if (hasKeyword(q, "acid", "transaction", "transactions", "commit", "rollback")) {
                return """
                        DBMS Transactions & ACID Properties:
                        • Atomicity: All operations succeed or all roll back completely.
                        • Consistency: Transactions preserve database invariants, constraints, and foreign keys.
                        • Isolation: Concurrent transactions do not corrupt each other (controlled via isolation levels like Read Committed / Serializable).
                        • Durability: Committed changes survive crashes via write-ahead logs.""";
            }
            return """
                    DBMS Normalization & BCNF:
                    • 1NF: Atomic column values, no repeating groups.
                    • 2NF: In 1NF + no partial dependency on part of a composite primary key.
                    • 3NF: In 2NF + no transitive dependency (non-key -> non-key).
                    • BCNF (Boyce-Codd Normal Form): For every non-trivial functional dependency X -> Y, X must be a superkey. Eliminates update, insert, and delete anomalies cleanly.""";
        }
        if (hasKeyword(q, "cpu scheduling", "scheduling", "round robin", "sjf", "fcfs", "paging", "virtual memory", "operating system", "os")) {
            return """
                    Operating Systems — CPU Scheduling & Memory:
                    • FCFS: Simple non-preemptive FIFO; can cause the convoy effect for short jobs behind long CPU bursts.
                    • SJF / SRTF: Picks shortest burst next; minimizes average waiting time, though long jobs risk starvation.
                    • Round Robin: Preemptive fixed time quantum (q); ideal for interactive fairness & low response time.
                    • Paging & Virtual Memory: Divides logical memory into fixed pages mapped to physical frames via a page table (cached in TLB) so programs exceed physical RAM cleanly.""";
        }
        if (hasKeyword(q, "tcp", "udp", "osi", "http", "https", "dns", "networking", "computer networks")) {
            return """
                    Computer Networks — TCP vs UDP & Web Protocols:
                    • TCP: Connection-oriented (3-way handshake), reliable ordered delivery, congestion & flow control — used by HTTP/HTTPS, SSH, DB connections.
                    • UDP: Connectionless, minimal header overhead, low latency without retransmission guarantees — used by DNS, video streaming, WebRTC/Jitsi media.
                    • HTTP/REST methods: `GET` (read), `POST` (create), `PUT`/`PATCH` (update), `DELETE` (remove).""";
        }
        return null;
    }

    private String tryEvaluateMath(String q) {
        String expr = q.replaceAll("^(what is|calculate|compute|solve|eval|evaluate)\\s+", "")
                .replaceAll("[?=]+$", "")
                .trim();
        if (!expr.matches("[0-9.+\\-*/^()%\\s]+") || !expr.matches(".*[+\\-*/^%].*")) {
            return null;
        }
        try {
            double result = evaluateArithmetic(expr);
            if (Double.isNaN(result) || Double.isInfinite(result)) {
                return "Math error: division by zero or invalid operation in `" + expr + "`.";
            }
            String formatted = (result == Math.rint(result) && Math.abs(result) < 1e15)
                    ? String.valueOf((long) result)
                    : String.format(Locale.US, "%.6f", result).replaceAll("0+$", "").replaceAll("\\.$", "");
            return "Calculation:\n`" + expr + " = " + formatted + "`";
        } catch (Exception ignored) {
            return null;
        }
    }

    private double evaluateArithmetic(String expr) {
        return new Object() {
            int pos = -1, ch;
            void nextChar() { ch = (++pos < expr.length()) ? expr.charAt(pos) : -1; }
            boolean eat(int charToEat) {
                while (ch == ' ') nextChar();
                if (ch == charToEat) { nextChar(); return true; }
                return false;
            }
            double parse() {
                nextChar();
                double x = parseExpression();
                while (ch == ' ') nextChar();
                if (pos < expr.length()) throw new IllegalArgumentException("Unexpected char");
                return x;
            }
            double parseExpression() {
                double x = parseTerm();
                for (;;) {
                    if (eat('+')) x += parseTerm();
                    else if (eat('-')) x -= parseTerm();
                    else return x;
                }
            }
            double parseTerm() {
                double x = parseFactor();
                for (;;) {
                    if (eat('*')) x *= parseFactor();
                    else if (eat('/')) x /= parseFactor();
                    else if (eat('%')) x %= parseFactor();
                    else return x;
                }
            }
            double parseFactor() {
                double x = parseUnary();
                if (eat('^')) x = Math.pow(x, parseFactor());
                return x;
            }
            double parseUnary() {
                if (eat('+')) return parseUnary();
                if (eat('-')) return -parseUnary();
                double x;
                int startPos = this.pos;
                if (eat('(')) {
                    x = parseExpression();
                    if (!eat(')')) throw new IllegalArgumentException("Unbalanced parentheses");
                } else if ((ch >= '0' && ch <= '9') || ch == '.') {
                    while ((ch >= '0' && ch <= '9') || ch == '.') nextChar();
                    x = Double.parseDouble(expr.substring(startPos, this.pos));
                } else {
                    throw new IllegalArgumentException("Unexpected token");
                }
                return x;
            }
        }.parse();
    }

    private String buildClassroomContext(User user, String query, Long subjectId) {
        StringBuilder ctx = new StringBuilder();
        ctx.append("User: ").append(user.getFullName())
           .append(" (Role: ").append(user.getRole())
           .append(user.getBranch() != null ? ", Branch: " + user.getBranch() : "")
           .append(")\n");
        ctx.append("Knowledge Base Match:\n")
           .append(aiStudyService.answerDoubtFromKnowledgeBase(query, subjectId)).append("\n");
        List<Assignment> assignments = assessmentService.getAllAssignments();
        if (!assignments.isEmpty()) {
            ctx.append("Active Assignments: ");
            assignments.stream().limit(3).forEach(a -> ctx.append(a.getTitle())
                    .append(" (Due ").append(a.getDueDate()).append("); "));
        }
        return ctx.toString();
    }

    private String callGemini(String prompt, String context, List<ChatbotMessage> history) {
        try {
            String fullPrompt = "You are a helpful Virtual Classroom AI Tutor. Keep answers clear, concise, and grounded in this context:\n"
                    + context + "\nRecent conversation:\n" + formatHistory(history) + "\nStudent question: " + prompt;
            Map<String, Object> payload = Map.of(
                    "contents", List.of(Map.of("parts", List.of(Map.of("text", fullPrompt))))
            );
            String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + geminiApiKey;
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                return root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText(null);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String callOpenAi(String prompt, String context, List<ChatbotMessage> history) {
        try {
            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content",
                    "You are a helpful Virtual Classroom AI Tutor. Use this live classroom context:\n" + context));
            for (ChatbotMessage m : history.stream().skip(Math.max(0, history.size() - 6)).toList()) {
                messages.add(Map.of(
                        "role", "USER".equals(m.getSenderType()) ? "user" : "assistant",
                        "content", m.getContent()
                ));
            }
            messages.add(Map.of("role", "user", "content", prompt));

            Map<String, Object> payload = Map.of("model", "gpt-4o-mini", "messages", messages);
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.openai.com/v1/chat/completions"))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + openAiApiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                return root.path("choices").path(0).path("message").path("content").asText(null);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String callOllama(String prompt, String context, List<ChatbotMessage> history) {
        try {
            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content",
                    "You are a helpful Virtual Classroom AI Tutor. Context:\n" + context));
            for (ChatbotMessage m : history.stream().skip(Math.max(0, history.size() - 6)).toList()) {
                messages.add(Map.of(
                        "role", "USER".equals(m.getSenderType()) ? "user" : "assistant",
                        "content", m.getContent()
                ));
            }
            messages.add(Map.of("role", "user", "content", prompt));

            Map<String, Object> payload = Map.of("model", ollamaModel, "messages", messages, "stream", false);
            HttpRequest req = HttpRequest.newBuilder(URI.create(ollamaUrl))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                return root.path("message").path("content").asText(null);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String callOpenRouter(String prompt, String context, List<ChatbotMessage> history) {
        try {
            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content",
                    "You are a helpful Virtual Classroom AI Tutor. Use this live classroom context:\n" + context));
            for (ChatbotMessage m : history.stream().skip(Math.max(0, history.size() - 6)).toList()) {
                messages.add(Map.of(
                        "role", "USER".equals(m.getSenderType()) ? "user" : "assistant",
                        "content", m.getContent()
                ));
            }
            messages.add(Map.of("role", "user", "content", prompt));

            String model = hasText(openRouterModel) ? openRouterModel : "google/gemini-2.0-flash-exp:free";
            Map<String, Object> payload = Map.of("model", model, "messages", messages);
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://openrouter.ai/api/v1/chat/completions"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + openRouterApiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                return root.path("choices").path(0).path("message").path("content").asText(null);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    String lookupLiveWebAnswer(String query) {
        String topic = extractSearchTopic(query);
        if (!hasText(topic)) {
            return null;
        }

        // 1. Wikipedia Search -> REST Summary (accurate, fast, unauthenticated)
        String wiki = fetchWikipediaSummary(topic);
        if (hasText(wiki)) {
            return wiki;
        }

        // 2. DuckDuckGo Instant Answer API fallback
        return fetchDuckDuckGoSummary(topic);
    }

    private String fetchWikipediaSummary(String topic) {
        try {
            String url = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch="
                    + URLEncoder.encode(topic, StandardCharsets.UTF_8)
                    + "&gsrlimit=3&prop=extracts|info&inprop=url&exintro=1&explaintext=1&exsentences=5&format=json";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "VirtualClassroomBot/1.0")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return null;
            }
            JsonNode pagesNode = objectMapper.readTree(resp.body()).path("query").path("pages");
            if (!pagesNode.isObject() || pagesNode.isEmpty()) {
                return null;
            }

            List<JsonNode> pages = new ArrayList<>();
            pagesNode.elements().forEachRemaining(pages::add);
            pages.sort(Comparator.comparingInt(p -> p.path("index").asInt(999)));

            for (JsonNode page : pages) {
                String title = page.path("title").asText("").trim();
                String extract = page.path("extract").asText("").trim();
                String lowerExtract = extract.toLowerCase(Locale.ROOT);
                if (!hasText(extract) || lowerExtract.contains("may refer to:")) {
                    continue;
                }
                String fullUrl = page.path("fullurl").asText("").trim();
                return title + "\n\n" + extract + (hasText(fullUrl) ? "\n\nSource: " + fullUrl : "");
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String fetchDuckDuckGoSummary(String topic) {
        try {
            String url = "https://api.duckduckgo.com/?q="
                    + URLEncoder.encode(topic, StandardCharsets.UTF_8)
                    + "&format=json&no_html=1&skip_disambig=1";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("User-Agent", "VirtualClassroomBot/1.0")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                String heading = root.path("Heading").asText("").trim();
                String abs = root.path("AbstractText").asText("").trim();
                String ans = root.path("Answer").asText("").trim();
                String text = hasText(ans) ? ans : abs;
                if (!hasText(text) && root.path("RelatedTopics").isArray() && !root.path("RelatedTopics").isEmpty()) {
                    text = root.path("RelatedTopics").get(0).path("Text").asText("").trim();
                }
                if (hasText(text)) {
                    String src = root.path("AbstractURL").asText("").trim();
                    return (hasText(heading) ? heading + "\n\n" : "") + text + (hasText(src) ? "\n\nSource: " + src : "");
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    String extractSearchTopic(String query) {
        String cleaned = query.trim()
                .replaceAll("^(?i)(please\\s+|can you\\s+|could you\\s+|tell me\\s+)+", "")
                .replaceAll("^(?i)(what is|what are|what was|what were|who is|who are|who was|who invented|who discovered|who created|who founded|where is|where are|when was|when did|why is|why do|how does|how do|explain|define|meaning of|history of|difference between)\\s+", "")
                .replaceAll("^(?i)(the|a|an)\\s+", "")
                .replaceAll("[?!.]+$", "")
                .trim();
        if (cleaned.isEmpty()) {
            cleaned = query.trim();
        }
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (Set.of("java", "python", "rust", "go", "kotlin", "swift", "ruby", "c++", "typescript").contains(lower)) {
            return cleaned + " programming language";
        }
        if (Set.of("docker", "kubernetes", "react", "angular", "spring boot", "git").contains(lower)) {
            return cleaned + " software";
        }
        return cleaned;
    }

    private String formatHistory(List<ChatbotMessage> history) {
        StringBuilder sb = new StringBuilder();
        history.stream().skip(Math.max(0, history.size() - 6))
                .forEach(m -> sb.append(m.getSenderType()).append(": ").append(m.getContent()).append("\n"));
        return sb.toString();
    }

    private boolean hasKeyword(String haystack, String... phrases) {
        for (String phrase : phrases) {
            Pattern p = Pattern.compile("(?<![a-z0-9])" + Pattern.quote(phrase) + "(?![a-z0-9])");
            if (p.matcher(haystack).find()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private record LocalAnswer(String text, String mode) {}
}
