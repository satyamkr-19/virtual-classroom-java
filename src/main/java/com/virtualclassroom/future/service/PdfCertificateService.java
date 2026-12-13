package com.virtualclassroom.future.service;

import com.virtualclassroom.model.AssignmentSubmission;
import com.virtualclassroom.model.QuizAttempt;
import com.virtualclassroom.model.User;
import com.virtualclassroom.service.AssessmentService;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class PdfCertificateService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final GamificationService gamificationService;
    private final AssessmentService assessmentService;

    public PdfCertificateService(GamificationService gamificationService,
                                 AssessmentService assessmentService) {
        this.gamificationService = gamificationService;
        this.assessmentService = assessmentService;
    }

    public byte[] generateCertificateAndTranscriptPdf(User student) {
        var profile = gamificationService.getStudentProfile(student);
        List<QuizAttempt> quizzes = assessmentService.getStudentAttempts(student.getId());
        List<AssignmentSubmission> assignments = assessmentService.getSubmissionsForStudent(student.getId());

        String branchYear = (student.getBranch() != null ? student.getBranch().name() : "GENERAL")
                + (student.getAcademicYear() != null ? " / " + student.getAcademicYear().name() : "");
        String certId = "VC-" + student.getId() + "-" + LocalDate.now().getYear();
        String issuedOn = LocalDate.now().format(DATE_FMT);
        boolean meritQualified = profile.materialsCompleted() >= 1 || profile.avgQuizScore() >= 50 || profile.xp() >= 50;

        StringBuilder s = new StringBuilder();
        // Page background card & crisp double border
        s.append("0.97 0.96 0.94 rg 24 24 547 794 re f\n");
        s.append("0.15 0.15 0.17 RG 1.8 w 24 24 547 794 re S\n");
        s.append("0.55 0.54 0.50 RG 0.8 w 32 32 531 778 re S\n");

        // Header dark obsidian banner
        s.append("0.09 0.09 0.11 rg 32 728 531 82 re f\n");
        addText(s, "/F2", 18, 1, 1, 1, 52, 782, "VIRTUAL CLASSROOM");
        addText(s, "/F1", 10, 0.82, 0.81, 0.78, 52, 764, "OFFICIAL ACADEMIC TRANSCRIPT & COMPLETION CERTIFICATE");
        addText(s, "/F1", 9, 0.75, 0.74, 0.70, 52, 745, "Credential ID: " + certId + "   |   Issued: " + issuedOn);

        // Recipient block
        addText(s, "/F1", 10, 0.40, 0.40, 0.42, 52, 696, "THIS ACADEMIC RECORD IS PROUDLY PRESENTED TO");
        addText(s, "/F2", 22, 0.10, 0.10, 0.12, 52, 668, student.getFullName());
        addText(s, "/F1", 11, 0.30, 0.30, 0.32, 52, 646,
                "Username: @" + student.getUsername() + "   |   Branch & Year: " + branchYear
                        + "   |   Status: " + (meritQualified ? "MERIT ELIGIBLE" : "IN PROGRESS"));

        // Horizontal divider
        s.append("0.80 0.79 0.75 RG 0.8 w 52 630 m 543 630 l S\n");

        // KPI Box
        s.append("0.93 0.92 0.89 rg 52 544 491 74 re f\n");
        s.append("0.78 0.77 0.73 RG 0.7 w 52 544 491 74 re S\n");
        addText(s, "/F2", 11, 0.12, 0.12, 0.14, 68, 597, "LEARNING PERFORMANCE SUMMARY");
        addText(s, "/F1", 10.5, 0.18, 0.18, 0.20, 68, 577,
                String.format("Level: %d (%d XP)      Materials Completed: %d      Focus Minutes: %d min",
                        profile.level(), profile.xp(), profile.materialsCompleted(), profile.totalFocusMinutes()));
        addText(s, "/F1", 10.5, 0.18, 0.18, 0.20, 68, 558,
                String.format("Quizzes Taken: %d (Avg: %d%%)      Assignments Submitted: %d      Live Classes: %d",
                        profile.quizzesTaken(), profile.avgQuizScore(), profile.assignmentsSubmitted(), profile.liveClassesAttended()));

        // Earned Badges
        addText(s, "/F2", 11, 0.12, 0.12, 0.14, 52, 514, "EARNED BADGES & RECOGNITIONS");
        String badgesLine = profile.badges().isEmpty()
                ? "Complete your first study material, quiz, or focus block to unlock achievement badges."
                : String.join("  |  ", profile.badges());
        addText(s, "/F1", 9.5, 0.25, 0.25, 0.27, 52, 496, truncateAscii(badgesLine, 88));

        s.append("0.82 0.81 0.77 RG 0.6 w 52 480 m 543 480 l S\n");

        // Quizzes Transcript Table
        int y = 456;
        addText(s, "/F2", 11, 0.12, 0.12, 0.14, 52, y, "ASSESSMENT & QUIZ TRANSCRIPT");
        y -= 20;
        if (quizzes.isEmpty()) {
            addText(s, "/F1", 9.5, 0.42, 0.42, 0.44, 52, y, "No MCQ quizzes attempted yet.");
            y -= 18;
        } else {
            for (int i = 0; i < Math.min(5, quizzes.size()); i++) {
                QuizAttempt qa = quizzes.get(i);
                String row = String.format("- [%s] %s   |   Score: %d/%d (%d%%)   |   %s",
                        qa.getQuiz().getSubject().getCode(),
                        truncateAscii(qa.getQuiz().getTitle(), 38),
                        qa.getScore(), qa.getTotalMarks(), qa.getPercentage(),
                        qa.getSubmittedAt().format(DATE_FMT));
                addText(s, "/F1", 9.5, 0.18, 0.18, 0.20, 56, y, row);
                y -= 16;
            }
        }

        y -= 14;
        addText(s, "/F2", 11, 0.12, 0.12, 0.14, 52, y, "ASSIGNMENT & CODING LAB SUBMISSIONS");
        y -= 20;
        if (assignments.isEmpty()) {
            addText(s, "/F1", 9.5, 0.42, 0.42, 0.44, 52, y, "No assignment submissions recorded yet.");
        } else {
            for (int i = 0; i < Math.min(5, assignments.size()); i++) {
                AssignmentSubmission sub = assignments.get(i);
                String gradeText = sub.getMarksObtained() != null
                        ? sub.getMarksObtained() + "/" + sub.getAssignment().getMaxMarks()
                        : "Pending Review";
                String row = String.format("- [%s] %s   |   Marks: %s   |   %s",
                        sub.getAssignment().getSubject().getCode(),
                        truncateAscii(sub.getAssignment().getTitle(), 38),
                        gradeText,
                        sub.getSubmittedAt().format(DATE_FMT));
                addText(s, "/F1", 9.5, 0.18, 0.18, 0.20, 56, y, row);
                y -= 16;
            }
        }

        // Signature Footer
        s.append("0.45 0.44 0.40 RG 0.8 w 52 96 m 220 96 l S\n");
        addText(s, "/F1", 9, 0.35, 0.35, 0.37, 52, 82, "Academic Coordinator / Faculty Lead");

        s.append("0.45 0.44 0.40 RG 0.8 w 375 96 m 543 96 l S\n");
        addText(s, "/F1", 9, 0.35, 0.35, 0.37, 375, 82, "Virtual Classroom Verification (" + certId + ")");

        return buildPdfDocument(s.toString());
    }

    private void addText(StringBuilder stream,
                         String fontRef,
                         double size,
                         double r, double g, double b,
                         int x, int y,
                         String text) {
        stream.append("BT ")
              .append(fontRef).append(" ").append(size).append(" Tf ")
              .append(r).append(" ").append(g).append(" ").append(b).append(" rg ")
              .append(x).append(" ").append(y).append(" Td ")
              .append("(").append(escapePdfText(text)).append(") Tj ET\n");
    }

    private String escapePdfText(String raw) {
        if (raw == null) return "";
        String ascii = raw
                .replace('\u2014', '-')
                .replace('\u2013', '-')
                .replace('\u2022', '*')
                .replaceAll("[^\\x20-\\x7E]", " ");
        return ascii.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private String truncateAscii(String text, int max) {
        if (text == null) return "";
        String clean = text.trim();
        return clean.length() <= max ? clean : clean.substring(0, max - 3) + "...";
    }

    private byte[] buildPdfDocument(String contentStream) {
        StringBuilder pdf = new StringBuilder();
        pdf.append("%PDF-1.4\n");

        int obj1 = pdf.length();
        pdf.append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");

        int obj2 = pdf.length();
        pdf.append("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n");

        int obj3 = pdf.length();
        pdf.append("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R ")
           .append("/Resources << /Font << /F1 5 0 R /F2 6 0 R >> >> >> endobj\n");

        int obj4 = pdf.length();
        pdf.append("4 0 obj << /Length ").append(contentStream.length()).append(" >> stream\n")
           .append(contentStream).append("endstream endobj\n");

        int obj5 = pdf.length();
        pdf.append("5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n");

        int obj6 = pdf.length();
        pdf.append("6 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >> endobj\n");

        int xref = pdf.length();
        pdf.append("xref\n0 7\n");
        pdf.append("0000000000 65535 f \n");
        pdf.append(String.format("%010d 00000 n \n", obj1));
        pdf.append(String.format("%010d 00000 n \n", obj2));
        pdf.append(String.format("%010d 00000 n \n", obj3));
        pdf.append(String.format("%010d 00000 n \n", obj4));
        pdf.append(String.format("%010d 00000 n \n", obj5));
        pdf.append(String.format("%010d 00000 n \n", obj6));
        pdf.append("trailer << /Size 7 /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF");
        return pdf.toString().getBytes(StandardCharsets.US_ASCII);
    }
}
