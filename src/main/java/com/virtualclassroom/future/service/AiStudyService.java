package com.virtualclassroom.future.service;

import com.virtualclassroom.model.*;
import com.virtualclassroom.repository.*;
import com.virtualclassroom.service.FileStorageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class AiStudyService {

    private static final Pattern PDF_TEXT_PATTERN = Pattern.compile("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)\\s*Tj");

    private static final Set<String> STOP_WORDS = Set.of(
            "what", "when", "where", "which", "who", "whom", "whose", "how", "why",
            "can", "could", "would", "should", "will", "shall", "may", "might",
            "please", "explain", "tell", "about", "give", "define", "definition",
            "difference", "between", "compare", "does", "did", "are", "was", "were",
            "the", "and", "for", "with", "from", "this", "that", "these", "those",
            "into", "have", "has", "had", "use", "used", "using", "example", "examples",
            "write", "code", "program", "note", "notes", "help", "mean", "meaning"
    );

    private final StudyMaterialRepository materialRepository;
    private final DoubtQuestionRepository doubtRepository;
    private final QuizRepository quizRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final FileStorageService fileStorageService;

    public AiStudyService(StudyMaterialRepository materialRepository,
                          DoubtQuestionRepository doubtRepository,
                          QuizRepository quizRepository,
                          AssignmentSubmissionRepository submissionRepository,
                          FileStorageService fileStorageService) {
        this.materialRepository = materialRepository;
        this.doubtRepository = doubtRepository;
        this.quizRepository = quizRepository;
        this.submissionRepository = submissionRepository;
        this.fileStorageService = fileStorageService;
    }

    public StudySummary generateSummaryAndFlashcards(Long materialId) {
        StudyMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException("Material not found: " + materialId));

        String extractedText = extractReadableText(material);
        List<String> keyPoints = extractKeySentences(extractedText, material);
        List<Flashcard> flashcards = buildFlashcards(material, keyPoints);
        String summaryParagraph = String.join(" ", keyPoints);

        return new StudySummary(material, summaryParagraph, keyPoints, flashcards);
    }

    public String answerDoubtFromKnowledgeBase(String questionText, Long subjectId) {
        String cleanQuestion = questionText == null ? "" : questionText.trim();
        Set<String> queryTerms = tokenize(cleanQuestion);

        List<StudyMaterial> materials = subjectId != null
                ? materialRepository.findBySubjectIdOrderByCreatedAtDesc(subjectId)
                : materialRepository.findAllByOrderByCreatedAtDesc();

        List<DoubtQuestion> solvedDoubts = doubtRepository.search(subjectId, true, null);
        if (solvedDoubts.isEmpty() && subjectId == null) {
            solvedDoubts = doubtRepository.search(null, null, null);
        }

        List<String> relevantNotes = new ArrayList<>();
        for (StudyMaterial m : materials) {
            String text = m.getTitle() + ". " + (m.getDescription() != null ? m.getDescription() : "")
                    + " " + extractReadableText(m);
            if (overlapScore(queryTerms, tokenize(text)) > 0) {
                relevantNotes.add("From [" + m.getSubject().getCode() + " - " + m.getTitle() + "]: "
                        + String.join(" ", extractKeySentences(text, m).stream().limit(2).toList()));
            }
        }

        List<String> relatedSolutions = new ArrayList<>();
        for (DoubtQuestion dq : solvedDoubts) {
            if (overlapScore(queryTerms, tokenize(dq.getTitle() + " " + dq.getContent())) > 0
                    && !dq.getAnswers().isEmpty()) {
                relatedSolutions.add("Related solved doubt \"" + dq.getTitle() + "\": "
                        + dq.getAnswers().get(0).getContent());
            }
        }

        StringBuilder reply = new StringBuilder();
        reply.append("AI Study Assistant (Course-Grounded Draft):\n\n");
        if (!relatedSolutions.isEmpty()) {
            reply.append("1) Closest Verified Answer in Classroom:\n")
                 .append(relatedSolutions.get(0)).append("\n\n");
        }
        if (!relevantNotes.isEmpty()) {
            reply.append("2) Relevant Course Material Highlights:\n");
            relevantNotes.stream().limit(2).forEach(n -> reply.append("• ").append(n).append("\n"));
            reply.append("\n");
        }
        if (relatedSolutions.isEmpty() && relevantNotes.isEmpty()) {
            reply.append("No direct match was found in uploaded notes yet. ")
                 .append("Tip: Break the concept into definitions, time/space trade-offs, and a small worked example, ")
                 .append("and post it to the Doubt Forum or Live Whiteboard for faculty review.");
        } else {
            reply.append("Note: Always cross-check with your faculty during live doubt sessions.");
        }
        return reply.toString();
    }

    @Transactional
    public Quiz generateDraftQuizFromMaterial(Long materialId, User creator) {
        StudyMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException("Material not found: " + materialId));

        StudySummary summary = generateSummaryAndFlashcards(materialId);
        Quiz quiz = new Quiz();
        quiz.setTitle("AI Practice Quiz: " + material.getTitle());
        quiz.setDescription("Auto-generated practice MCQs from " + material.getSubject().getCode() + " study material.");
        quiz.setSubject(material.getSubject());
        quiz.setCreatedBy(creator);
        quiz.setTimeLimitMinutes(10);
        quiz.setPublished(true);

        List<String> points = summary.keyPoints();
        int count = Math.min(3, Math.max(1, points.size()));
        for (int i = 0; i < count; i++) {
            String fact = points.get(i);
            QuizQuestion qq = new QuizQuestion();
            qq.setQuiz(quiz);
            qq.setQuestionText("According to '" + material.getTitle() + "', which statement is accurate? (Concept " + (i + 1) + ")");
            qq.setOptionA(truncate(fact, 220));
            qq.setOptionB("It guarantees O(n^3) worst-case runtime in every scenario.");
            qq.setOptionC("It eliminates the need for any data structure or indexing.");
            qq.setOptionD("None of the concepts apply to " + material.getSubject().getCode() + ".");
            qq.setCorrectOption("A");
            qq.setMarks(2);
            quiz.getQuestions().add(qq);
        }
        return quizRepository.save(quiz);
    }

    public List<SimilarityAlert> checkSubmissionSimilarity(Long assignmentId) {
        List<AssignmentSubmission> subs = submissionRepository.findByAssignmentIdOrderBySubmittedAtDesc(assignmentId);
        List<SimilarityAlert> alerts = new ArrayList<>();
        for (int i = 0; i < subs.size(); i++) {
            for (int j = i + 1; j < subs.size(); j++) {
                AssignmentSubmission a = subs.get(i);
                AssignmentSubmission b = subs.get(j);
                Set<String> tokensA = tokenize(a.getSubmissionText());
                Set<String> tokensB = tokenize(b.getSubmissionText());
                if (tokensA.isEmpty() || tokensB.isEmpty()) continue;

                double sim = jaccard(tokensA, tokensB);
                int pct = (int) Math.round(sim * 100);
                if (pct >= 45) {
                    alerts.add(new SimilarityAlert(
                            a.getStudent().getFullName(),
                            b.getStudent().getFullName(),
                            pct
                    ));
                }
            }
        }
        return alerts;
    }

    private String extractReadableText(StudyMaterial material) {
        if (material.isLocalFile() && material.getContentType() != null
                && material.getContentType().contains("pdf")) {
            try {
                byte[] bytes = fileStorageService.loadAsResource(material.getStoredPath())
                        .getInputStream().readAllBytes();
                String raw = new String(bytes, StandardCharsets.ISO_8859_1);
                Matcher m = PDF_TEXT_PATTERN.matcher(raw);
                StringBuilder sb = new StringBuilder();
                while (m.find()) {
                    sb.append(m.group(1)
                            .replace("\\(", "(")
                            .replace("\\)", ")")
                            .replace("\\\\", "\\"))
                      .append(" ");
                }
                if (!sb.isEmpty()) {
                    return sb.toString();
                }
            } catch (IOException ignored) {
            }
        }
        return (material.getTitle() != null ? material.getTitle() + ". " : "")
                + (material.getDescription() != null ? material.getDescription() : "");
    }

    private List<String> extractKeySentences(String text, StudyMaterial material) {
        String combined = (text == null || text.isBlank())
                ? material.getTitle() + ". " + material.getDescription()
                : text;
        List<String> sentences = Arrays.stream(combined.split("(?<=[.!?])\\s+|\\s{2,}"))
                .map(String::trim)
                .filter(s -> s.length() > 12)
                .distinct()
                .limit(5)
                .collect(Collectors.toList());
        if (sentences.isEmpty()) {
            sentences.add(material.getTitle() + " (" + material.getSubject().getName() + ")");
        }
        return sentences;
    }

    private List<Flashcard> buildFlashcards(StudyMaterial material, List<String> keyPoints) {
        List<Flashcard> cards = new ArrayList<>();
        for (int i = 0; i < keyPoints.size(); i++) {
            String point = keyPoints.get(i);
            String prompt;
            String answer = point;
            int colon = point.indexOf(':');
            if (colon > 2 && colon < 45) {
                prompt = "Explain: " + point.substring(0, colon).trim();
                answer = point.substring(colon + 1).trim();
            } else {
                prompt = material.getSubject().getCode() + " Key Concept #" + (i + 1) + " (" + material.getTitle() + ")";
            }
            cards.add(new Flashcard(prompt, answer));
        }
        return cards;
    }

    public CourseMatches findCourseMatches(String questionText, Long subjectId) {
        String cleanQuestion = questionText == null ? "" : questionText.trim();
        Set<String> queryTerms = tokenize(cleanQuestion);
        if (queryTerms.isEmpty()) {
            return new CourseMatches(List.of(), List.of());
        }

        List<StudyMaterial> materials = subjectId != null
                ? materialRepository.findBySubjectIdOrderByCreatedAtDesc(subjectId)
                : materialRepository.findAllByOrderByCreatedAtDesc();

        List<DoubtQuestion> doubts = doubtRepository.search(subjectId, true, null);

        List<String> relevantNotes = new ArrayList<>();
        for (StudyMaterial m : materials) {
            String text = m.getTitle() + ". " + (m.getDescription() != null ? m.getDescription() : "")
                    + " " + extractReadableText(m);
            if (overlapScore(queryTerms, tokenize(text)) > 0) {
                relevantNotes.add("[" + m.getSubject().getCode() + " - " + m.getTitle() + "]: "
                        + String.join(" ", extractKeySentences(text, m).stream().limit(2).toList()));
            }
        }

        List<String> relatedSolutions = new ArrayList<>();
        for (DoubtQuestion dq : doubts) {
            if (overlapScore(queryTerms, tokenize(dq.getTitle() + " " + dq.getContent())) > 0
                    && !dq.getAnswers().isEmpty()) {
                relatedSolutions.add("Solved Doubt \"" + dq.getTitle() + "\": "
                        + dq.getAnswers().get(0).getContent());
            }
        }

        return new CourseMatches(
                relatedSolutions.stream().limit(2).toList(),
                relevantNotes.stream().limit(3).toList()
        );
    }

    private Set<String> tokenize(String text) {
        if (text == null) return Set.of();
        return Arrays.stream(text.toLowerCase().replaceAll("[^a-z0-9+ ]", " ").split("\\s+"))
                .map(w -> w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w)
                .filter(w -> w.length() > 1 && !STOP_WORDS.contains(w))
                .collect(Collectors.toSet());
    }

    private long overlapScore(Set<String> a, Set<String> b) {
        return a.stream().filter(b::contains).count();
    }

    private double jaccard(Set<String> a, Set<String> b) {
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        return union.isEmpty() ? 0.0 : (double) intersection.size() / union.size();
    }

    private String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    public record Flashcard(String front, String back) {}
    public record StudySummary(StudyMaterial material, String summary, List<String> keyPoints, List<Flashcard> flashcards) {}
    public record SimilarityAlert(String studentA, String studentB, int similarityPercent) {}
    public record CourseMatches(List<String> solvedDoubts, List<String> materialHighlights) {}
}
