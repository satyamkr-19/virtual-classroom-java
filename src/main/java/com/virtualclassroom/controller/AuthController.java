package com.virtualclassroom.controller;

import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.service.AnalyticsService;
import com.virtualclassroom.service.AssessmentService;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserService userService;
    private final ClassroomService classroomService;
    private final AssessmentService assessmentService;
    private final AnalyticsService analyticsService;

    public AuthController(UserService userService,
                          ClassroomService classroomService,
                          AssessmentService assessmentService,
                          AnalyticsService analyticsService) {
        this.userService = userService;
        this.classroomService = classroomService;
        this.assessmentService = assessmentService;
        this.analyticsService = analyticsService;
    }

    @GetMapping("/")
    public String home(Authentication authentication, Model model) {
        if (authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getPrincipal())) {
            return "redirect:/dashboard";
        }
        model.addAttribute("summary", analyticsService.getPlatformSummary());
        return "auth/landing";
    }

    @GetMapping("/login")
    public String loginPage(@RequestParam(required = false) String error,
                            @RequestParam(required = false) String logout,
                            Model model) {
        model.addAttribute("loginError", error);
        model.addAttribute("loggedOut", logout != null);
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("branches", Branch.values());
        model.addAttribute("years", AcademicYear.values());
        return "auth/register";
    }

    @PostMapping("/register")
    public String handleRegister(@RequestParam String username,
                                 @RequestParam String password,
                                 @RequestParam String confirmPassword,
                                 @RequestParam String fullName,
                                 @RequestParam(required = false) String email,
                                 @RequestParam(required = false) String phoneNumber,
                                 @RequestParam Role role,
                                 @RequestParam Branch branch,
                                 @RequestParam(required = false) AcademicYear academicYear,
                                 @RequestParam(required = false) String assignedSubject,
                                 RedirectAttributes redirectAttributes) {
        if (!password.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("errorMsg", "Passwords do not match.");
            return "redirect:/register";
        }
        try {
            userService.registerUser(username, password, fullName, email, phoneNumber,
                    role, branch, academicYear, assignedSubject);
            redirectAttributes.addFlashAttribute("successMsg",
                    "Registration submitted! An administrator will approve your account shortly.");
            return "redirect:/login";
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
            return "redirect:/register";
        }
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        model.addAttribute("announcements", classroomService.getAllAnnouncements());
        model.addAttribute("recentMaterials", classroomService.searchMaterials(null, null, null, null).stream().limit(5).toList());
        model.addAttribute("recentDoubts", classroomService.searchDoubts(null, null, null).stream().limit(5).toList());
        model.addAttribute("summary", analyticsService.getPlatformSummary());
        model.addAttribute("mySubjects", classroomService.getSubjectsForBranchAndYear(user.getBranch(), user.getAcademicYear()));

        if (user.getRole() == Role.STUDENT) {
            var allMaterials = classroomService.searchMaterials(null, null, user.getBranch(), null);
            var completedIds = classroomService.getCompletedMaterialIds(user.getId());
            long completedInBranch = allMaterials.stream().filter(m -> completedIds.contains(m.getId())).count();
            int progressPct = allMaterials.isEmpty() ? 0 : (int) Math.round((completedInBranch * 100.0) / allMaterials.size());
            model.addAttribute("studentProgressPct", progressPct);
            model.addAttribute("completedMaterialsCount", completedInBranch);
            model.addAttribute("branchMaterialsCount", allMaterials.size());
            model.addAttribute("quizAttempts", assessmentService.getStudentAttempts(user.getId()));
            model.addAttribute("submissions", assessmentService.getSubmissionsForStudent(user.getId()));
        }
        return "dashboard";
    }
}
