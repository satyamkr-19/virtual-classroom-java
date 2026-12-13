package com.virtualclassroom.controller;

import com.virtualclassroom.future.service.CodeLabService;
import com.virtualclassroom.model.Assignment;
import com.virtualclassroom.model.AssignmentSubmission;
import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.service.AssessmentService;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.FileStorageService;
import com.virtualclassroom.service.UserService;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
@RequestMapping("/assignments")
public class AssignmentController {

    private final AssessmentService assessmentService;
    private final ClassroomService classroomService;
    private final UserService userService;
    private final FileStorageService fileStorageService;
    private final CodeLabService codeLabService;

    public AssignmentController(AssessmentService assessmentService,
                                ClassroomService classroomService,
                                UserService userService,
                                FileStorageService fileStorageService,
                                CodeLabService codeLabService) {
        this.assessmentService = assessmentService;
        this.classroomService = classroomService;
        this.userService = userService;
        this.fileStorageService = fileStorageService;
        this.codeLabService = codeLabService;
    }

    @GetMapping
    public String listAssignments(Model model) {
        model.addAttribute("assignments", assessmentService.getAllAssignments());
        model.addAttribute("subjects", classroomService.getAllSubjects());
        return "assignments/list";
    }

    @PostMapping("/create")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String createAssignment(@RequestParam String title,
                                   @RequestParam(required = false) String description,
                                   @RequestParam Long subjectId,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueDate,
                                   @RequestParam(defaultValue = "100") int maxMarks,
                                   @RequestParam(required = false) MultipartFile attachment,
                                   @RequestParam(defaultValue = "false") boolean codingAssignment,
                                   @RequestParam(required = false) String starterCode,
                                   @RequestParam(required = false) String expectedOutput,
                                   Authentication authentication,
                                   RedirectAttributes redirectAttributes) {
        User creator = userService.getByUsername(authentication.getName());
        Assignment created = assessmentService.createAssignment(
                title, description, subjectId, dueDate, maxMarks, creator, attachment,
                codingAssignment, starterCode, expectedOutput
        );
        redirectAttributes.addFlashAttribute("successMsg",
                codingAssignment ? "Auto-graded Java coding assignment created." : "Assignment created.");
        return "redirect:/assignments/" + created.getId();
    }

    @GetMapping("/{id}")
    public String viewAssignment(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        Assignment assignment = assessmentService.getAssignmentById(id);
        model.addAttribute("assignment", assignment);

        if (user.getRole() == Role.FACULTY || user.getRole() == Role.ADMIN) {
            model.addAttribute("submissions", assessmentService.getSubmissionsForAssignment(id));
        } else {
            model.addAttribute("mySubmission", assessmentService.getStudentSubmission(id, user.getId()).orElse(null));
        }
        return "assignments/detail";
    }

    @PostMapping("/{id}/submit")
    public String submitAssignment(@PathVariable Long id,
                                   @RequestParam(required = false) String submissionText,
                                   @RequestParam(required = false) MultipartFile file,
                                   Authentication authentication,
                                   RedirectAttributes redirectAttributes) {
        User student = userService.getByUsername(authentication.getName());
        assessmentService.submitAssignment(id, student, submissionText, file);
        redirectAttributes.addFlashAttribute("successMsg", "Assignment submitted successfully.");
        return "redirect:/assignments/" + id;
    }

    @PostMapping("/{id}/auto-grade")
    public String submitAndAutoGrade(@PathVariable Long id,
                                     @RequestParam String sourceCode,
                                     Authentication authentication,
                                     RedirectAttributes redirectAttributes) {
        User student = userService.getByUsername(authentication.getName());
        try {
            AssignmentSubmission sub = assessmentService.submitAndAutoGradeCodingAssignment(id, student, sourceCode, codeLabService);
            redirectAttributes.addFlashAttribute("successMsg",
                    "Auto-Graded: " + sub.getMarksObtained() + " / " + sub.getAssignment().getMaxMarks()
                            + " marks — " + sub.getFeedback());
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/assignments/" + id;
    }

    @PostMapping("/submissions/{subId}/grade")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String gradeSubmission(@PathVariable Long subId,
                                  @RequestParam Long assignmentId,
                                  @RequestParam Integer marksObtained,
                                  @RequestParam(required = false) String feedback,
                                  RedirectAttributes redirectAttributes) {
        assessmentService.gradeSubmission(subId, marksObtained, feedback);
        redirectAttributes.addFlashAttribute("successMsg", "Submission graded.");
        return "redirect:/assignments/" + assignmentId;
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String deleteAssignment(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        assessmentService.deleteAssignment(id);
        redirectAttributes.addFlashAttribute("successMsg", "Assignment deleted.");
        return "redirect:/assignments";
    }

    @GetMapping("/{id}/attachment")
    public ResponseEntity<Resource> downloadAttachment(@PathVariable Long id) {
        Assignment a = assessmentService.getAssignmentById(id);
        if (a.getAttachmentPath() == null) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = fileStorageService.loadAsResource(a.getAttachmentPath());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + a.getAttachmentName() + "\"")
                .body(resource);
    }

    @GetMapping("/submissions/{subId}/file")
    public ResponseEntity<Resource> downloadSubmissionFile(@PathVariable Long subId,
                                                           @RequestParam Long assignmentId) {
        AssignmentSubmission sub = assessmentService.getSubmissionsForAssignment(assignmentId).stream()
                .filter(s -> s.getId().equals(subId))
                .findFirst()
                .orElse(null);
        if (sub == null || sub.getStoredPath() == null) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = fileStorageService.loadAsResource(sub.getStoredPath());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + sub.getFileName() + "\"")
                .body(resource);
    }
}
