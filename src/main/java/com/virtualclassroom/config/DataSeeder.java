package com.virtualclassroom.config;

import com.virtualclassroom.model.*;
import com.virtualclassroom.model.enums.*;
import com.virtualclassroom.repository.*;
import com.virtualclassroom.service.FileStorageService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final StudyMaterialRepository materialRepository;
    private final DoubtQuestionRepository doubtRepository;
    private final DoubtAnswerRepository answerRepository;
    private final QuizRepository quizRepository;
    private final AssignmentRepository assignmentRepository;
    private final AnnouncementRepository announcementRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;

    public DataSeeder(UserRepository userRepository,
                      SubjectRepository subjectRepository,
                      StudyMaterialRepository materialRepository,
                      DoubtQuestionRepository doubtRepository,
                      DoubtAnswerRepository answerRepository,
                      QuizRepository quizRepository,
                      AssignmentRepository assignmentRepository,
                      AnnouncementRepository announcementRepository,
                      ChatMessageRepository chatMessageRepository,
                      PasswordEncoder passwordEncoder,
                      FileStorageService fileStorageService) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.materialRepository = materialRepository;
        this.doubtRepository = doubtRepository;
        this.answerRepository = answerRepository;
        this.quizRepository = quizRepository;
        this.assignmentRepository = assignmentRepository;
        this.announcementRepository = announcementRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.passwordEncoder = passwordEncoder;
        this.fileStorageService = fileStorageService;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }

        User admin = new User();
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode("admin123"));
        admin.setFullName("System Administrator");
        admin.setEmail("admin@virtualclassroom.edu");
        admin.setPhoneNumber("9800000001");
        admin.setRole(Role.ADMIN);
        admin.setStatus(AccountStatus.APPROVED);
        userRepository.save(admin);

        User facSharma = createUser("prof_sharma", "faculty123", "Prof. A. K. Sharma",
                "sharma@virtualclassroom.edu", "9822001122", Role.FACULTY, AccountStatus.APPROVED,
                Branch.COMP, null, "Data Structures & Algorithms");
        User facPatel = createUser("prof_patel", "faculty123", "Prof. R. Patel",
                "patel@virtualclassroom.edu", "9822003344", Role.FACULTY, AccountStatus.APPROVED,
                Branch.IT, null, "Database Management Systems");
        createUser("dr_mehta", "faculty123", "Dr. S. Mehta",
                "mehta@virtualclassroom.edu", "9822005566", Role.FACULTY, AccountStatus.PENDING,
                Branch.ENTC, null, "Digital Signal Processing");

        User studRahul = createUser("rahul_k", "student123", "Rahul Kulkarni",
                "rahul@student.edu", "9765001100", Role.STUDENT, AccountStatus.APPROVED,
                Branch.COMP, AcademicYear.TE, null);
        User studPriya = createUser("priya_s", "student123", "Priya Deshmukh",
                "priya@student.edu", "9765002200", Role.STUDENT, AccountStatus.APPROVED,
                Branch.IT, AcademicYear.SE, null);
        createUser("aman_v", "student123", "Aman Verma",
                "aman@student.edu", "9765003300", Role.STUDENT, AccountStatus.APPROVED,
                Branch.MECH, AcademicYear.BE, null);
        createUser("neha_d", "student123", "Neha Deshpande",
                "neha@student.edu", "9765004400", Role.STUDENT, AccountStatus.PENDING,
                Branch.COMP, AcademicYear.FE, null);

        Subject dsa = subjectRepository.save(new Subject("CS301", "Data Structures & Algorithms", Branch.COMP, AcademicYear.TE,
                "Trees, graphs, dynamic programming, and algorithm complexity."));
        Subject dbms = subjectRepository.save(new Subject("IT202", "Database Management Systems", Branch.IT, AcademicYear.SE,
                "Relational algebra, SQL normalization, indexing, and transactions."));
        Subject os = subjectRepository.save(new Subject("CS302", "Operating Systems", Branch.COMP, AcademicYear.TE,
                "Processes, CPU scheduling, deadlocks, memory management, and file systems."));
        subjectRepository.save(new Subject("FE101", "Engineering Mathematics I", Branch.COMP, AcademicYear.FE,
                "Differential calculus, matrices, and vector spaces."));
        subjectRepository.save(new Subject("ME401", "CAD/CAM & Automation", Branch.MECH, AcademicYear.BE,
                "Computer-aided design, CNC programming, and industrial robotics."));
        subjectRepository.save(new Subject("EC301", "Digital Signal Processing", Branch.ENTC, AcademicYear.TE,
                "DFT, FFT, FIR & IIR filter design."));

        // Generate a real, valid, browser-renderable sample PDF for immediate testing
        byte[] samplePdfBytes = buildSamplePdf(
                "CS301 - Data Structures & Algorithms",
                "Lecture 1: Asymptotic Complexity & Binary Trees",
                "1. Big-O Notation measures upper bound growth rate.",
                "2. Binary Search Tree (BST): O(log n) average search.",
                "3. AVL & Red-Black Trees keep height O(log n).",
                "4. Traversals: Inorder, Preorder, Postorder, Level-order."
        );
        FileStorageService.StoredFile storedPdf = fileStorageService.storeBytes(
                samplePdfBytes, "materials", "CS301-Lecture1-Trees.pdf", "application/pdf"
        );

        StudyMaterial mat1 = new StudyMaterial();
        mat1.setTitle("Lecture 1: Trees & Asymptotic Complexity");
        mat1.setDescription("Complete slide deck covering Big-O analysis, BST operations, and balanced trees.");
        mat1.setType(MaterialType.PDF);
        mat1.setSubject(dsa);
        mat1.setUploadedBy(facSharma);
        mat1.setFileName(storedPdf.originalName());
        mat1.setStoredPath(storedPdf.relativePath());
        mat1.setContentType(storedPdf.contentType());
        mat1.setFileSize(storedPdf.size());
        materialRepository.save(mat1);

        StudyMaterial mat2 = new StudyMaterial();
        mat2.setTitle("DBMS Normalization & BCNF Video Lecture");
        mat2.setDescription("Step-by-step walkthrough of 1NF, 2NF, 3NF, and BCNF with solved university examples.");
        mat2.setType(MaterialType.VIDEO);
        mat2.setSubject(dbms);
        mat2.setUploadedBy(facPatel);
        mat2.setExternalUrl("https://www.youtube.com/embed/UrYLYV7WSHM");
        materialRepository.save(mat2);

        StudyMaterial mat3 = new StudyMaterial();
        mat3.setTitle("CPU Scheduling Algorithms Summary");
        mat3.setDescription("Comparison of FCFS, SJF, Round Robin, and Priority Scheduling.");
        mat3.setType(MaterialType.PPT);
        mat3.setSubject(os);
        mat3.setUploadedBy(facSharma);
        mat3.setExternalUrl("https://www.geeksforgeeks.org/cpu-scheduling-in-operating-systems/");
        materialRepository.save(mat3);

        DoubtQuestion q1 = new DoubtQuestion();
        q1.setTitle("Difference between B-Tree and B+ Tree in DBMS indexing?");
        q1.setContent("Why do relational databases like MySQL InnoDB prefer B+ Trees over standard B-Trees for table indexes?");
        q1.setSubject(dbms);
        q1.setAskedBy(studPriya);
        q1.setUpvotes(4);
        q1.setResolved(true);
        q1 = doubtRepository.save(q1);

        DoubtAnswer a1 = new DoubtAnswer();
        a1.setQuestion(q1);
        a1.setAuthor(facPatel);
        a1.setContent("In a B+ Tree, all actual record pointers live in the leaf nodes, which are linked sequentially. "
                + "Internal nodes only store keys, giving a much higher branching factor (fewer disk I/Os) and ultra-fast range queries.");
        a1.setUpvotes(5);
        a1.setAccepted(true);
        answerRepository.save(a1);

        DoubtQuestion q2 = new DoubtQuestion();
        q2.setTitle("When should we use Merge Sort vs Quick Sort?");
        q2.setContent("Both have O(n log n) average complexity. How do we choose between them in practice?");
        q2.setSubject(dsa);
        q2.setAskedBy(studRahul);
        q2.setUpvotes(2);
        q2.setResolved(false);
        doubtRepository.save(q2);

        Quiz quiz = new Quiz();
        quiz.setTitle("DSA Quick Check: Trees & Complexity");
        quiz.setDescription("5-minute diagnostic quiz covering time complexity and binary trees.");
        quiz.setSubject(dsa);
        quiz.setCreatedBy(facSharma);
        quiz.setTimeLimitMinutes(10);
        quiz.setPublished(true);

        QuizQuestion qq1 = new QuizQuestion();
        qq1.setQuiz(quiz);
        qq1.setQuestionText("What is the worst-case time complexity of searching in a balanced AVL Tree?");
        qq1.setOptionA("O(1)");
        qq1.setOptionB("O(log n)");
        qq1.setOptionC("O(n)");
        qq1.setOptionD("O(n log n)");
        qq1.setCorrectOption("B");
        qq1.setMarks(2);

        QuizQuestion qq2 = new QuizQuestion();
        qq2.setQuiz(quiz);
        qq2.setQuestionText("Which traversal of a Binary Search Tree produces elements in sorted ascending order?");
        qq2.setOptionA("Preorder");
        qq2.setOptionB("Postorder");
        qq2.setOptionC("Inorder");
        qq2.setOptionD("Level-order");
        qq2.setCorrectOption("C");
        qq2.setMarks(2);

        QuizQuestion qq3 = new QuizQuestion();
        qq3.setQuiz(quiz);
        qq3.setQuestionText("Which data structure is primarily used for Breadth-First Search (BFS)?");
        qq3.setOptionA("Stack");
        qq3.setOptionB("Queue");
        qq3.setOptionC("Priority Heap");
        qq3.setOptionD("Hash Set only");
        qq3.setCorrectOption("B");
        qq3.setMarks(2);

        quiz.getQuestions().addAll(List.of(qq1, qq2, qq3));
        quizRepository.save(quiz);

        Assignment assignment = new Assignment();
        assignment.setTitle("Implement AVL Tree Rotations in Java");
        assignment.setDescription("Write a Java program supporting LL, RR, LR, and RL rotations and submit your GitHub/solution summary or PDF report.");
        assignment.setSubject(dsa);
        assignment.setCreatedBy(facSharma);
        assignment.setDueDate(LocalDate.now().plusDays(10));
        assignment.setMaxMarks(25);
        assignmentRepository.save(assignment);

        Assignment codingLab = new Assignment();
        codingLab.setTitle("Java Lab 1: Factorial Auto-Grader");
        codingLab.setDescription("Read an integer n from standard input using Scanner and print n! (factorial of n). Test cases run automatically via Java 21 Code Lab.");
        codingLab.setSubject(dsa);
        codingLab.setCreatedBy(facSharma);
        codingLab.setDueDate(LocalDate.now().plusDays(14));
        codingLab.setMaxMarks(30);
        codingLab.setCodingAssignment(true);
        codingLab.setStarterCode("""
                import java.util.Scanner;

                public class Main {
                    public static void main(String[] args) {
                        Scanner sc = new Scanner(System.in);
                        int n = sc.hasNextInt() ? sc.nextInt() : 0;
                        long fact = 1;
                        for (int i = 2; i <= n; i++) fact *= i;
                        System.out.println(fact);
                    }
                }
                """);
        codingLab.setExpectedOutput("5 => 120\n0 => 1\n4 => 24");
        assignmentRepository.save(codingLab);

        Announcement ann1 = new Announcement();
        ann1.setTitle("Welcome to the Modernized Virtual Classroom!");
        ann1.setContent("All study materials, live subject chat rooms, quizzes, and assignments are now live. Check your branch subjects and complete Lecture 1.");
        ann1.setPostedBy(admin);
        ann1.setPinned(true);
        announcementRepository.save(ann1);

        Announcement ann2 = new Announcement();
        ann2.setTitle("CS301 Mid-Term Quiz & Lab Submission Schedule");
        ann2.setContent("Please complete the DSA Quick Check quiz and submit Assignment 1 before the deadline.");
        ann2.setBranch(Branch.COMP);
        ann2.setAcademicYear(AcademicYear.TE);
        ann2.setPostedBy(facSharma);
        ann2.setPinned(false);
        announcementRepository.save(ann2);

        ChatMessage cm1 = new ChatMessage();
        cm1.setSubject(dsa);
        cm1.setSender(facSharma);
        cm1.setContent("Welcome to CS301 Live Classroom Chat! Feel free to discuss tree rotations or ask quick questions here.");
        chatMessageRepository.save(cm1);

        ChatMessage cm2 = new ChatMessage();
        cm2.setSubject(dsa);
        cm2.setSender(studRahul);
        cm2.setContent("Thank you, Professor! Just started reviewing the Lecture 1 PDF.");
        chatMessageRepository.save(cm2);
    }

    private User createUser(String username, String password, String fullName, String email,
                            String phone, Role role, AccountStatus status,
                            Branch branch, AcademicYear year, String subject) {
        User u = new User();
        u.setUsername(username);
        u.setPassword(passwordEncoder.encode(password));
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPhoneNumber(phone);
        u.setRole(role);
        u.setStatus(status);
        u.setBranch(branch);
        u.setAcademicYear(year);
        u.setAssignedSubject(subject);
        return userRepository.save(u);
    }

    private byte[] buildSamplePdf(String title, String... lines) {
        StringBuilder stream = new StringBuilder();
        stream.append("BT /F1 18 Tf 50 740 Td (").append(escapePdf(title)).append(") Tj ");
        stream.append("/F1 12 Tf 0 -32 Td ");
        for (String line : lines) {
            stream.append("(").append(escapePdf(line)).append(") Tj 0 -22 Td ");
        }
        stream.append("ET");
        String streamContent = stream.toString();

        StringBuilder pdf = new StringBuilder();
        pdf.append("%PDF-1.4\n");
        int obj1 = pdf.length();
        pdf.append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");
        int obj2 = pdf.length();
        pdf.append("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n");
        int obj3 = pdf.length();
        pdf.append("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n");
        int obj4 = pdf.length();
        pdf.append("4 0 obj << /Length ").append(streamContent.length()).append(" >> stream\n")
                .append(streamContent).append("\nendstream endobj\n");
        int obj5 = pdf.length();
        pdf.append("5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n");
        int xref = pdf.length();
        pdf.append("xref\n0 6\n");
        pdf.append("0000000000 65535 f \n");
        pdf.append(String.format("%010d 00000 n \n", obj1));
        pdf.append(String.format("%010d 00000 n \n", obj2));
        pdf.append(String.format("%010d 00000 n \n", obj3));
        pdf.append(String.format("%010d 00000 n \n", obj4));
        pdf.append(String.format("%010d 00000 n \n", obj5));
        pdf.append("trailer << /Size 6 /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF");
        return pdf.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private String escapePdf(String text) {
        return text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }
}
