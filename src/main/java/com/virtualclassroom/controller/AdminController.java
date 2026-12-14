package com.virtualclassroom.controller;

import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.service.AnalyticsService;
import com.virtualclassroom.service.BackupService;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserService userService;
    private final ClassroomService classroomService;
    private final AnalyticsService analyticsService;
    private final BackupService backupService;

    public AdminController(UserService userService,
                           ClassroomService classroomService,
                           AnalyticsService analyticsService,
                           BackupService backupService) {
        this.userService = userService;
        this.classroomService = classroomService;
        this.analyticsService = analyticsService;
        this.backupService = backupService;
    }

    @GetMapping("/approvals")
    public String approvals(Model model) {
        model.addAttribute("pendingStudents", userService.getPendingByRole(Role.STUDENT));
        model.addAttribute("pendingFaculty", userService.getPendingByRole(Role.FACULTY));
        return "admin/approvals";
    }

    @GetMapping("/users")
    public String users(Model model) {
        model.addAttribute("students", userService.getApprovedByRole(Role.STUDENT));
        model.addAttribute("faculty", userService.getApprovedByRole(Role.FACULTY));
        model.addAttribute("rejectedUsers", userService.getRejectedUsers());
        return "admin/users";
    }

    @PostMapping("/users/{id}/reapprove")
    public String reapproveUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        userService.approveUser(id);
        redirectAttributes.addFlashAttribute("successMsg", "User approved and restored.");
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/reset-password")
    public String resetUserPassword(@PathVariable Long id,
                                    @RequestParam String newPassword,
                                    RedirectAttributes redirectAttributes) {
        try {
            userService.resetPassword(id, newPassword);
            redirectAttributes.addFlashAttribute("successMsg", "Password reset successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/approve")
    public String approveUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        userService.approveUser(id);
        redirectAttributes.addFlashAttribute("successMsg", "User approved and notified.");
        return "redirect:/admin/approvals";
    }

    @PostMapping("/users/{id}/reject")
    public String rejectUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        userService.rejectUser(id);
        redirectAttributes.addFlashAttribute("successMsg", "Signup request declined.");
        return "redirect:/admin/approvals";
    }

    @PostMapping("/users/{id}/delete")
    public String deleteUser(@PathVariable Long id,
                             Authentication authentication,
                             RedirectAttributes redirectAttributes) {
        try {
            userService.deleteUser(id, authentication.getName());
            redirectAttributes.addFlashAttribute("successMsg", "User removed.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @GetMapping("/subjects")
    public String subjects(Model model) {
        model.addAttribute("subjects", classroomService.getAllSubjects());
        model.addAttribute("branches", Branch.values());
        model.addAttribute("years", AcademicYear.values());
        return "admin/subjects";
    }

    @PostMapping("/subjects/create")
    public String createSubject(@RequestParam String code,
                                @RequestParam String name,
                                @RequestParam Branch branch,
                                @RequestParam AcademicYear academicYear,
                                @RequestParam(required = false) String description,
                                RedirectAttributes redirectAttributes) {
        try {
            classroomService.createSubject(code, name, branch, academicYear, description);
            redirectAttributes.addFlashAttribute("successMsg", "Subject created.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/admin/subjects";
    }

    @PostMapping("/subjects/{id}/delete")
    public String deleteSubject(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            classroomService.deleteSubject(id);
            redirectAttributes.addFlashAttribute("successMsg", "Subject deleted.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/admin/subjects";
    }

    @GetMapping("/analytics")
    public String analytics(Model model) {
        model.addAttribute("summary", analyticsService.getPlatformSummary());
        return "admin/analytics";
    }

    /**
     * Streams a live ZIP backup of the embedded H2 database to the Administrator.
     */
    @GetMapping("/backup/download")
    public ResponseEntity<byte[]> downloadDatabaseBackup() throws Exception {
        byte[] snapshot = backupService.createDatabaseSnapshotBytes();
        String filename = "virtual-classroom-backup-" + java.time.LocalDate.now() + ".zip";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(snapshot);
    }
}
