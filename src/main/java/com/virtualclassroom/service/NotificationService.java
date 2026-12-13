package com.virtualclassroom.service;

import com.virtualclassroom.model.Notification;
import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.AccountStatus;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.NotificationType;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.repository.NotificationRepository;
import com.virtualclassroom.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void notifyUser(User recipient, String title, String message, String link, NotificationType type) {
        if (recipient == null) return;
        notificationRepository.save(new Notification(recipient, title, message, link, type));
    }

    @Transactional
    public void notifyStudentsByScope(Branch branch, AcademicYear year, String title, String message, String link, NotificationType type) {
        List<User> students = userRepository.findByRoleAndStatusOrderByCreatedAtDesc(Role.STUDENT, AccountStatus.APPROVED);
        for (User student : students) {
            boolean matchesBranch = (branch == null || student.getBranch() == branch);
            boolean matchesYear = (year == null || student.getAcademicYear() == year);
            if (matchesBranch && matchesYear) {
                notificationRepository.save(new Notification(student, title, message, link, type));
            }
        }
    }

    @Transactional
    public void notifyAdmins(String title, String message, String link, NotificationType type) {
        List<User> admins = userRepository.findByRoleAndStatusOrderByCreatedAtDesc(Role.ADMIN, AccountStatus.APPROVED);
        for (User admin : admins) {
            notificationRepository.save(new Notification(admin, title, message, link, type));
        }
    }

    public List<Notification> getRecentForUser(Long userId) {
        return notificationRepository.findTop20ByRecipientIdOrderByCreatedAtDesc(userId);
    }

    public long countUnread(Long userId) {
        return notificationRepository.countByRecipientIdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAllRead(Long userId) {
        List<Notification> unread = notificationRepository.findByRecipientIdAndIsReadFalse(userId);
        unread.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unread);
    }
}
