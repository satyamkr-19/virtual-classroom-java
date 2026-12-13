package com.virtualclassroom.controller;

import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.NotificationService;
import com.virtualclassroom.service.UserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AnnouncementController {

    private final ClassroomService classroomService;
    private final NotificationService notificationService;
    private final UserService userService;

    public AnnouncementController(ClassroomService classroomService,
                                  NotificationService notificationService,
                                  UserService userService) {
        this.classroomService = classroomService;
        this.notificationService = notificationService;
        this.userService = userService;
    }

    @GetMapping("/announcements")
    public String listAnnouncements(Model model) {
        model.addAttribute("announcements", classroomService.getAllAnnouncements());
        model.addAttribute("branches", Branch.values());
        model.addAttribute("years", AcademicYear.values());
        return "announcements";
    }

    @PostMapping("/announcements/create")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String createAnnouncement(@RequestParam String title,
                                     @RequestParam String content,
                                     @RequestParam(required = false) Branch branch,
                                     @RequestParam(required = false) AcademicYear academicYear,
                                     @RequestParam(defaultValue = "false") boolean pinned,
                                     Authentication authentication,
                                     RedirectAttributes redirectAttributes) {
        User author = userService.getByUsername(authentication.getName());
        classroomService.postAnnouncement(title, content, branch, academicYear, pinned, author);
        redirectAttributes.addFlashAttribute("successMsg", "Announcement published.");
        return "redirect:/announcements";
    }

    @PostMapping("/announcements/{id}/delete")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String deleteAnnouncement(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        classroomService.deleteAnnouncement(id);
        redirectAttributes.addFlashAttribute("successMsg", "Announcement removed.");
        return "redirect:/announcements";
    }

    @PostMapping("/notifications/read-all")
    public String markAllNotificationsRead(Authentication authentication,
                                           @RequestParam(defaultValue = "/dashboard") String backUrl) {
        User user = userService.getByUsername(authentication.getName());
        notificationService.markAllRead(user.getId());
        return "redirect:" + backUrl;
    }
}
