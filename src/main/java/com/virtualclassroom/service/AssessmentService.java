package com.virtualclassroom.service;

import com.virtualclassroom.model.*;
import com.virtualclassroom.model.enums.NotificationType;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class AssessmentService {

    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository submissionRepository;
    private final SubjectRepository subjectRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;

    public AssessmentService(QuizRepository quizRepository,
                             QuizAttemptRepository quizAttemptRepository,
                             AssignmentRepository assignmentRepository,
                             AssignmentSubmissionRepository submissionRepository,
                             SubjectRepository subjectRepository,
                             FileStorageService fileStorageService,
                             NotificationService notificationService) {
        this.quizRepository = quizRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.subjectRepository = subjectRepository;
        this.fileStorageService = fileStorageService;
        this.notificationService = notificationService;
    }

    public List<Quiz> getQuizzesForUser(User user) {
        if (user.getRole() == Role.STUDENT) {
            return quizRepository.findByPublishedTrueOrderByCreatedAtDesc();
        }
        return quizRepository.findAllByOrderByCreatedAtDesc();
    }

    public Quiz getQuizById(Long id) {
        return quizRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Quiz not found: " + id));
    }

    @Transactional
    public Quiz createQuiz(String title, String description, Long subjectId, int timeLimitMinutes, User creator) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> new IllegalArgumentException("Subject not found: " + subjectId));
        Quiz quiz = new Quiz();
        quiz.setTitle(title.trim());
        quiz.setDescription(description != null ? description.trim() : "");
        quiz.setSubject(subject);
        quiz.setTimeLimitMinutes(Math.max(1, timeLimitMinutes));
        quiz.setCreatedBy(creator);
        quiz.setPublished(true);
        Quiz saved = quizRepository.save(quiz);

        notificationService.notifyStudentsByScope(
                subject.getBranch(),
                subject.getAcademicYear(),
                "New Quiz: " + saved.getTitle(),
                "Subject: " + subject.getName() + " (" + saved.getTimeLimitMinutes() + " min)",
                "/quizzes/" + saved.getId(),
                NotificationType.QUIZ
        );
        return saved;
    }

    @Transactional
    public void addQuizQuestion(Long quizId,
                                String questionText,
                                String optionA,
                                String optionB,
                                String optionC,
                                String optionD,
                                String correctOption,
                                int marks) {
        Quiz quiz = getQuizById(quizId);
        QuizQuestion q = new QuizQuestion();
        q.setQuiz(quiz);
        q.setQuestionText(questionText.trim());
        q.setOptionA(optionA.trim());
        q.setOptionB(optionB.trim());
        q.setOptionC(optionC.trim());
        q.setOptionD(optionD.trim());
        q.setCorrectOption(correctOption.trim().toUpperCase());
        q.setMarks(Math.max(1, marks));
        quiz.getQuestions().add(q);
        quizRepository.save(quiz);
    }

    @Transactional
    public QuizAttempt submitQuiz(Long quizId, User student, Map<String, String> submittedParams) {
        Quiz quiz = getQuizById(quizId);
        int score = 0;
        int totalMarks = 0;

        for (QuizQuestion q : quiz.getQuestions()) {
            totalMarks += q.getMarks();
            String selected = submittedParams.get("q_" + q.getId());
            if (selected != null && selected.trim().equalsIgnoreCase(q.getCorrectOption())) {
                score += q.getMarks();
            }
        }

        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(quiz);
        attempt.setStudent(student);
        attempt.setScore(score);
        attempt.setTotalMarks(totalMarks);
        attempt.setSubmittedAt(LocalDateTime.now());
        return quizAttemptRepository.save(attempt);
    }

    public List<QuizAttempt> getStudentAttempts(Long studentId) {
        return quizAttemptRepository.findByStudentIdOrderBySubmittedAtDesc(studentId);
    }

    public List<QuizAttempt> getQuizAttempts(Long quizId) {
        return quizAttemptRepository.findByQuizIdOrderBySubmittedAtDesc(quizId);
    }

    @Transactional
    public void deleteQuizQuestion(Long quizId, Long questionId) {
        Quiz quiz = getQuizById(quizId);
        quiz.getQuestions().removeIf(q -> q.getId().equals(questionId));
        quizRepository.save(quiz);
    }

    @Transactional
    public void deleteQuiz(Long quizId) {
        quizAttemptRepository.deleteByQuizId(quizId);
        quizRepository.deleteById(quizId);
    }

    public List<Assignment> getAllAssignments() {
        return assignmentRepository.findAllByOrderByCreatedAtDesc();
    }

    public Assignment getAssignmentById(Long id) {
        return assignmentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found: " + id));
    }

    @Transactional
    public Assignment createAssignment(String title,
                                       String description,
                                       Long subjectId,
                                       LocalDate dueDate,
                                       int maxMarks,
                                       User creator,
                                       MultipartFile attachment) {
        return createAssignment(title, description, subjectId, dueDate, maxMarks, creator, attachment, false, null, null);
    }

    @Transactional
    public Assignment createAssignment(String title,
                                       String description,
                                       Long subjectId,
                                       LocalDate dueDate,
                                       int maxMarks,
                                       User creator,
                                       MultipartFile attachment,
                                       boolean codingAssignment,
                                       String starterCode,
                                       String expectedOutput) {
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> new IllegalArgumentException("Subject not found: " + subjectId));
        Assignment assignment = new Assignment();
        assignment.setTitle(title.trim());
        assignment.setDescription(description != null ? description.trim() : "");
        assignment.setSubject(subject);
        assignment.setDueDate(dueDate);
        assignment.setMaxMarks(Math.max(1, maxMarks));
        assignment.setCreatedBy(creator);
        assignment.setCodingAssignment(codingAssignment);
        if (codingAssignment) {
            assignment.setStarterCode(starterCode != null ? starterCode : "");
            assignment.setExpectedOutput(expectedOutput != null ? expectedOutput.trim() : "");
        }

        if (attachment != null && !attachment.isEmpty()) {
            FileStorageService.StoredFile stored = fileStorageService.store(attachment, "assignments");
            assignment.setAttachmentName(stored.originalName());
            assignment.setAttachmentPath(stored.relativePath());
        }

        Assignment saved = assignmentRepository.save(assignment);
        notificationService.notifyStudentsByScope(
                subject.getBranch(),
                subject.getAcademicYear(),
                "New Assignment: " + saved.getTitle(),
                "Due " + (dueDate != null ? dueDate.toString() : "soon") + " for " + subject.getCode(),
                "/assignments/" + saved.getId(),
                NotificationType.ASSIGNMENT
        );
        return saved;
    }

    @Transactional
    public AssignmentSubmission submitAssignment(Long assignmentId,
                                                 User student,
                                                 String submissionText,
                                                 MultipartFile file) {
        Assignment assignment = getAssignmentById(assignmentId);
        AssignmentSubmission submission = submissionRepository
                .findByAssignmentIdAndStudentId(assignmentId, student.getId())
                .orElseGet(AssignmentSubmission::new);

        submission.setAssignment(assignment);
        submission.setStudent(student);
        submission.setSubmissionText(submissionText != null ? submissionText.trim() : "");
        submission.setSubmittedAt(LocalDateTime.now());

        if (file != null && !file.isEmpty()) {
            fileStorageService.deleteIfExists(submission.getStoredPath());
            FileStorageService.StoredFile stored = fileStorageService.store(file, "submissions");
            submission.setFileName(stored.originalName());
            submission.setStoredPath(stored.relativePath());
        }
        return submissionRepository.save(submission);
    }

    @Transactional
    public AssignmentSubmission submitAndAutoGradeCodingAssignment(Long assignmentId,
                                                                     User student,
                                                                     String sourceCode,
                                                                     com.virtualclassroom.future.service.CodeLabService codeLabService) {
        Assignment assignment = getAssignmentById(assignmentId);
        if (!assignment.isCodingAssignment()) {
            throw new IllegalArgumentException("This assignment does not have Java auto-grading enabled.");
        }

        AssignmentSubmission submission = submissionRepository
                .findByAssignmentIdAndStudentId(assignmentId, student.getId())
                .orElseGet(AssignmentSubmission::new);

        submission.setAssignment(assignment);
        submission.setStudent(student);
        String cleanCode = sourceCode != null ? sourceCode : "";
        submission.setSubmissionText(cleanCode.length() > 2000 ? cleanCode.substring(0, 2000) : cleanCode);
        submission.setSubmittedAt(LocalDateTime.now());

        var result = codeLabService.compileAndTestJava(cleanCode, assignment.getExpectedOutput(), assignment.getMaxMarks());
        submission.setMarksObtained(result.awardedMarks());
        String report = result.report();
        submission.setFeedback(report.length() > 495 ? report.substring(0, 492) + "..." : report);
        submission.setGradedAt(LocalDateTime.now());
        AssignmentSubmission saved = submissionRepository.save(submission);

        notificationService.notifyUser(
                student,
                "Coding Assignment Auto-Graded: " + assignment.getTitle(),
                "Passed " + result.passedCount() + "/" + result.totalCount()
                        + " cases (" + result.awardedMarks() + "/" + assignment.getMaxMarks() + " marks)",
                "/assignments/" + assignment.getId(),
                NotificationType.ASSIGNMENT
        );
        return saved;
    }

    @Transactional
    public void gradeSubmission(Long submissionId, Integer marks, String feedback) {
        AssignmentSubmission sub = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + submissionId));
        sub.setMarksObtained(marks);
        sub.setFeedback(feedback != null ? feedback.trim() : "");
        sub.setGradedAt(LocalDateTime.now());
        submissionRepository.save(sub);

        notificationService.notifyUser(
                sub.getStudent(),
                "Assignment Graded: " + sub.getAssignment().getTitle(),
                "You scored " + marks + "/" + sub.getAssignment().getMaxMarks(),
                "/assignments/" + sub.getAssignment().getId(),
                NotificationType.ASSIGNMENT
        );
    }

    @Transactional
    public void deleteAssignment(Long assignmentId) {
        Assignment a = getAssignmentById(assignmentId);
        for (AssignmentSubmission sub : submissionRepository.findByAssignmentIdOrderBySubmittedAtDesc(assignmentId)) {
            fileStorageService.deleteIfExists(sub.getStoredPath());
        }
        submissionRepository.deleteByAssignmentId(assignmentId);
        fileStorageService.deleteIfExists(a.getAttachmentPath());
        assignmentRepository.delete(a);
    }

    public Optional<AssignmentSubmission> getStudentSubmission(Long assignmentId, Long studentId) {
        return submissionRepository.findByAssignmentIdAndStudentId(assignmentId, studentId);
    }

    public List<AssignmentSubmission> getSubmissionsForAssignment(Long assignmentId) {
        return submissionRepository.findByAssignmentIdOrderBySubmittedAtDesc(assignmentId);
    }

    public List<AssignmentSubmission> getSubmissionsForStudent(Long studentId) {
        return submissionRepository.findByStudentIdOrderBySubmittedAtDesc(studentId);
    }
}
