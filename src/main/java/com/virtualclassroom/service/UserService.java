package com.virtualclassroom.service;

import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.*;
import com.virtualclassroom.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final FileStorageService fileStorageService;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       NotificationService notificationService,
                       FileStorageService fileStorageService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
        this.fileStorageService = fileStorageService;
    }

    public User getByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));
    }

    public User getById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));
    }

    @Transactional
    public User registerUser(String username,
                             String rawPassword,
                             String fullName,
                             String email,
                             String phoneNumber,
                             Role role,
                             Branch branch,
                             AcademicYear academicYear,
                             String assignedSubject) {
        String cleanUsername = username.trim().toLowerCase();
        if (userRepository.existsByUsername(cleanUsername)) {
            throw new IllegalArgumentException("Username '" + cleanUsername + "' is already taken.");
        }
        if (role == Role.ADMIN) {
            throw new IllegalArgumentException("Administrator accounts cannot be self-registered.");
        }

        User user = new User();
        user.setUsername(cleanUsername);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setFullName(fullName.trim());
        user.setEmail(email != null ? email.trim() : null);
        user.setPhoneNumber(phoneNumber != null ? phoneNumber.trim() : null);
        user.setRole(role);
        user.setStatus(AccountStatus.PENDING);
        user.setBranch(branch);
        user.setAcademicYear(role == Role.STUDENT ? academicYear : null);
        user.setAssignedSubject(role == Role.FACULTY ? assignedSubject : null);

        User saved = userRepository.save(user);
        notificationService.notifyAdmins(
                "New " + role.name() + " Signup Request",
                saved.getFullName() + " (" + saved.getUsername() + ") requested registration.",
                "/admin/approvals",
                NotificationType.APPROVAL
        );
        return saved;
    }

    @Transactional
    public User updateProfile(User currentUser,
                              String fullName,
                              String email,
                              String phoneNumber,
                              Branch branch,
                              AcademicYear academicYear,
                              String assignedSubject,
                              String newPassword) {
        currentUser.setFullName(fullName.trim());
        currentUser.setEmail(email != null ? email.trim() : null);
        currentUser.setPhoneNumber(phoneNumber != null ? phoneNumber.trim() : null);

        if (currentUser.getRole() != Role.ADMIN && branch != null) {
            currentUser.setBranch(branch);
        }
        if (currentUser.getRole() == Role.STUDENT && academicYear != null) {
            currentUser.setAcademicYear(academicYear);
        }
        if (currentUser.getRole() == Role.FACULTY && assignedSubject != null) {
            currentUser.setAssignedSubject(assignedSubject.trim());
        }
        if (newPassword != null && !newPassword.isBlank()) {
            currentUser.setPassword(passwordEncoder.encode(newPassword));
        }
        return userRepository.save(currentUser);
    }

    @Transactional
    public void approveUser(Long userId) {
        User user = getById(userId);
        user.setStatus(AccountStatus.APPROVED);
        userRepository.save(user);
        notificationService.notifyUser(
                user,
                "Account Approved",
                "Welcome to Virtual Classroom! Your account has been approved by the administrator.",
                "/dashboard",
                NotificationType.APPROVAL
        );
    }

    @Transactional
    public void rejectUser(Long userId) {
        User user = getById(userId);
        user.setStatus(AccountStatus.REJECTED);
        userRepository.save(user);
    }

    @Transactional
    public void deleteUser(Long userId, String currentAdminUsername) {
        User target = getById(userId);
        if (target.getUsername().equals(currentAdminUsername)) {
            throw new IllegalArgumentException("You cannot delete your own active admin account.");
        }
        userRepository.delete(target);
    }

    @Transactional
    public void resetPassword(Long userId, String newPassword) {
        if (newPassword == null || newPassword.trim().length() < 4) {
            throw new IllegalArgumentException("New password must be at least 4 characters.");
        }
        User target = getById(userId);
        target.setPassword(passwordEncoder.encode(newPassword.trim()));
        userRepository.save(target);
        notificationService.notifyUser(
                target,
                "Password Reset",
                "Your password was reset by an administrator. Please update it in My Profile.",
                "/profile",
                NotificationType.APPROVAL
        );
    }

    public List<User> getPendingByRole(Role role) {
        return userRepository.findByRoleAndStatusOrderByCreatedAtDesc(role, AccountStatus.PENDING);
    }

    public List<User> getApprovedByRole(Role role) {
        return userRepository.findByRoleAndStatusOrderByCreatedAtDesc(role, AccountStatus.APPROVED);
    }

    public List<User> getRejectedUsers() {
        return userRepository.findByStatusOrderByCreatedAtDesc(AccountStatus.REJECTED);
    }

    public List<User> getApprovedStudentsFiltered(Branch branch, AcademicYear year) {
        return userRepository.findByRoleAndStatusOrderByCreatedAtDesc(Role.STUDENT, AccountStatus.APPROVED)
                .stream()
                .filter(s -> branch == null || s.getBranch() == branch)
                .filter(s -> year == null || s.getAcademicYear() == year)
                .toList();
    }

    public long countPendingApprovals() {
        return userRepository.countByRoleAndStatus(Role.STUDENT, AccountStatus.PENDING)
                + userRepository.countByRoleAndStatus(Role.FACULTY, AccountStatus.PENDING);
    }

    @Transactional
    public void updateAvatar(User currentUser, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select an image file.");
        }
        String ct = file.getContentType();
        if (ct == null || !ct.startsWith("image/")) {
            throw new IllegalArgumentException("Only image files (PNG, JPG, WebP, GIF) are allowed.");
        }
        fileStorageService.deleteIfExists(currentUser.getAvatarPath());
        FileStorageService.StoredFile stored = fileStorageService.store(file, "avatars");
        currentUser.setAvatarPath(stored.relativePath());
        userRepository.save(currentUser);
    }
}
