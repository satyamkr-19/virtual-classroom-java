package com.virtualclassroom.controller;

import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.service.FileStorageService;
import com.virtualclassroom.service.UserService;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/profile")
public class ProfileController {

    private final UserService userService;
    private final FileStorageService fileStorageService;

    public ProfileController(UserService userService, FileStorageService fileStorageService) {
        this.userService = userService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public String viewProfile(Authentication authentication, Model model) {
        model.addAttribute("user", userService.getByUsername(authentication.getName()));
        model.addAttribute("branches", Branch.values());
        model.addAttribute("years", AcademicYear.values());
        return "profile";
    }

    @PostMapping("/update")
    public String updateProfile(Authentication authentication,
                                @RequestParam String fullName,
                                @RequestParam(required = false) String email,
                                @RequestParam(required = false) String phoneNumber,
                                @RequestParam(required = false) Branch branch,
                                @RequestParam(required = false) AcademicYear academicYear,
                                @RequestParam(required = false) String assignedSubject,
                                @RequestParam(required = false) String newPassword,
                                RedirectAttributes redirectAttributes) {
        User user = userService.getByUsername(authentication.getName());
        userService.updateProfile(user, fullName, email, phoneNumber, branch, academicYear, assignedSubject, newPassword);
        redirectAttributes.addFlashAttribute("successMsg", "Profile updated successfully.");
        return "redirect:/profile";
    }

    @PostMapping("/avatar")
    public String uploadAvatar(Authentication authentication,
                               @RequestParam("avatar") MultipartFile avatar,
                               RedirectAttributes redirectAttributes) {
        try {
            User user = userService.getByUsername(authentication.getName());
            userService.updateAvatar(user, avatar);
            redirectAttributes.addFlashAttribute("successMsg", "Profile picture updated.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/profile";
    }

    @GetMapping("/avatar/{userId}")
    public ResponseEntity<Resource> viewAvatar(@PathVariable Long userId) {
        User user = userService.getById(userId);
        if (user.getAvatarPath() == null || user.getAvatarPath().isBlank()) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = fileStorageService.loadAsResource(user.getAvatarPath());
        MediaType mediaType = user.getAvatarPath().toLowerCase().endsWith(".png")
                ? MediaType.IMAGE_PNG
                : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(mediaType).body(resource);
    }
}
