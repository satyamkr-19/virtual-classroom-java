package com.virtualclassroom.future.service;

import com.virtualclassroom.future.model.LiveSession;
import com.virtualclassroom.future.repository.LiveSessionRepository;
import com.virtualclassroom.model.Assignment;
import com.virtualclassroom.model.enums.NotificationType;
import com.virtualclassroom.repository.AssignmentRepository;
import com.virtualclassroom.service.NotificationService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class DeadlineReminderScheduler {

    private static final DateTimeFormatter ICS_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter ICS_DT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");

    private final AssignmentRepository assignmentRepository;
    private final LiveSessionRepository liveSessionRepository;
    private final NotificationService notificationService;
    private final Set<Long> remindedAssignmentIds = new HashSet<>();

    public DeadlineReminderScheduler(AssignmentRepository assignmentRepository,
                                     LiveSessionRepository liveSessionRepository,
                                     NotificationService notificationService) {
        this.assignmentRepository = assignmentRepository;
        this.liveSessionRepository = liveSessionRepository;
        this.notificationService = notificationService;
    }

    /**
     * Checks every 6 hours for assignments due within the next 48 hours and notifies target students.
     */
    @Scheduled(fixedDelay = 21_600_000L, initialDelay = 15_000L)
    public void sendUpcomingDeadlineReminders() {
        LocalDate today = LocalDate.now();
        LocalDate horizon = today.plusDays(2);
        List<Assignment> assignments = assignmentRepository.findAllByOrderByCreatedAtDesc();

        for (Assignment a : assignments) {
            if (a.getDueDate() != null
                    && !a.getDueDate().isBefore(today)
                    && !a.getDueDate().isAfter(horizon)
                    && !remindedAssignmentIds.contains(a.getId())) {
                notificationService.notifyStudentsByScope(
                        a.getSubject().getBranch(),
                        a.getSubject().getAcademicYear(),
                        "Deadline Reminder: " + a.getTitle(),
                        "Due on " + a.getDueDate() + " for " + a.getSubject().getCode(),
                        "/assignments/" + a.getId(),
                        NotificationType.ASSIGNMENT
                );
                remindedAssignmentIds.add(a.getId());
            }
        }
    }

    public String buildIcsCalendar() {
        StringBuilder ics = new StringBuilder();
        ics.append("BEGIN:VCALENDAR\r\n")
           .append("VERSION:2.0\r\n")
           .append("PRODID:-//Virtual Classroom//Academic Schedule 2027//EN\r\n")
           .append("CALSCALE:GREGORIAN\r\n");

        for (Assignment a : assignmentRepository.findAllByOrderByCreatedAtDesc()) {
            if (a.getDueDate() == null) continue;
            ics.append("BEGIN:VEVENT\r\n")
               .append("UID:assignment-").append(a.getId()).append("@virtualclassroom.edu\r\n")
               .append("DTSTART;VALUE=DATE:").append(a.getDueDate().format(ICS_DATE)).append("\r\n")
               .append("SUMMARY:[Assignment Due] ").append(escapeIcs(a.getTitle())).append(" (").append(a.getSubject().getCode()).append(")\r\n")
               .append("DESCRIPTION:").append(escapeIcs(a.getDescription())).append("\r\n")
               .append("END:VEVENT\r\n");
        }

        for (LiveSession s : liveSessionRepository.findAllByOrderByScheduledAtDesc()) {
            ics.append("BEGIN:VEVENT\r\n")
               .append("UID:live-").append(s.getId()).append("@virtualclassroom.edu\r\n")
               .append("DTSTART:").append(s.getScheduledAt().format(ICS_DT)).append("\r\n")
               .append("DTEND:").append(s.getScheduledAt().plusMinutes(s.getDurationMinutes()).format(ICS_DT)).append("\r\n")
               .append("SUMMARY:[Live Class] ").append(escapeIcs(s.getTitle())).append(" (").append(s.getSubject().getCode()).append(")\r\n")
               .append("DESCRIPTION:").append(escapeIcs(s.getMeetingRoomUrl())).append("\r\n")
               .append("END:VEVENT\r\n");
        }

        ics.append("END:VCALENDAR\r\n");
        return ics.toString();
    }

    private String escapeIcs(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
                   .replace("\r\n", "\\n")
                   .replace("\n", "\\n")
                   .replace(",", "\\,")
                   .replace(";", "\\;");
    }
}
