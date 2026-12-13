package com.virtualclassroom.controller;

import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.service.NotificationService;
import com.virtualclassroom.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;

@ControllerAdvice
public class GlobalModelAttributes {

    private final UserService userService;
    private final NotificationService notificationService;

    public GlobalModelAttributes(UserService userService, NotificationService notificationService) {
        this.userService = userService;
        this.notificationService = notificationService;
    }

    @ModelAttribute
    public void addCommonAttributes(Authentication authentication, Model model) {
        if (authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getPrincipal())) {
            try {
                User user = userService.getByUsername(authentication.getName());
                model.addAttribute("currentUser", user);
                model.addAttribute("unreadCount", notificationService.countUnread(user.getId()));
                model.addAttribute("recentNotifications", notificationService.getRecentForUser(user.getId()));
                if (user.getRole() == Role.ADMIN) {
                    model.addAttribute("pendingApprovalsCount", userService.countPendingApprovals());
                }
            } catch (Exception ignored) {
            }
        }
    }
}
