package com.virtualclassroom.controller;

import com.virtualclassroom.model.ContactMessage;
import com.virtualclassroom.model.enums.NotificationType;
import com.virtualclassroom.repository.ContactMessageRepository;
import com.virtualclassroom.service.NotificationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Handles public support inquiries (/contact) and Admin message triage (/admin/messages).
 */
@Controller
public class ContactController {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Set<String> VALID_CATEGORIES = Set.of("GENERAL", "TECHNICAL", "ACCOUNT", "ADMISSIONS");

    private final ContactMessageRepository contactMessageRepository;
    private final NotificationService notificationService;

    public ContactController(ContactMessageRepository contactMessageRepository,
                             NotificationService notificationService) {
        this.contactMessageRepository = contactMessageRepository;
        this.notificationService = notificationService;
    }

    /**
     * Renders the public Contact &amp; Helpdesk form.
     */
    @GetMapping("/contact")
    public String contactPage(@RequestParam(required = false) String sent, Model model) {
        model.addAttribute("sent", sent != null);
        return "contact";
    }

    /**
     * Validates and persists a contact inquiry and notifies approved Admins in-app.
     */
    @PostMapping("/contact")
    public String submitContact(@RequestParam String name,
                                @RequestParam String email,
                                @RequestParam(defaultValue = "GENERAL") String category,
                                @RequestParam String subject,
                                @RequestParam String message,
                                RedirectAttributes redirectAttributes) {
        String cleanName = name == null ? "" : name.trim();
        String cleanEmail = email == null ? "" : email.trim();
        String cleanSubject = subject == null ? "" : subject.trim();
        String cleanMessage = message == null ? "" : message.trim();
        String cleanCategory = VALID_CATEGORIES.contains(category) ? category : "GENERAL";

        if (cleanName.isBlank() || cleanSubject.isBlank() || cleanMessage.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMsg", "Please fill in your name, subject, and message.");
            return "redirect:/contact";
        }
        if (!EMAIL_PATTERN.matcher(cleanEmail).matches()) {
            redirectAttributes.addFlashAttribute("errorMsg", "Please enter a valid email address.");
            return "redirect:/contact";
        }

        contactMessageRepository.save(new ContactMessage(cleanName, cleanEmail, cleanCategory, cleanSubject, cleanMessage));
        notificationService.notifyAdmins(
                "New Contact Inquiry: " + cleanSubject,
                cleanName + " (" + cleanEmail + ") submitted a " + cleanCategory + " message.",
                "/admin/messages",
                NotificationType.ANNOUNCEMENT
        );

        redirectAttributes.addFlashAttribute("successMsg",
                "Thank you, " + cleanName + "! Your message has been received and forwarded to the Admin team.");
        return "redirect:/contact?sent";
    }

    /**
     * Displays submitted contact inquiries to Administrators.
     */
    @GetMapping("/admin/messages")
    @PreAuthorize("hasRole('ADMIN')")
    public String adminMessages(Model model) {
        model.addAttribute("messages", contactMessageRepository.findAllByOrderByCreatedAtDesc());
        return "admin/messages";
    }

    /**
     * Marks a contact inquiry as RESOLVED.
     */
    @PostMapping("/admin/messages/{id}/resolve")
    @PreAuthorize("hasRole('ADMIN')")
    public String resolveMessage(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        contactMessageRepository.findById(id).ifPresent(msg -> {
            msg.setStatus("RESOLVED");
            contactMessageRepository.save(msg);
        });
        redirectAttributes.addFlashAttribute("successMsg", "Inquiry marked as resolved.");
        return "redirect:/admin/messages";
    }
}
