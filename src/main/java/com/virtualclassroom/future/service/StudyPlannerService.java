package com.virtualclassroom.future.service;

import com.virtualclassroom.future.model.FocusSessionLog;
import com.virtualclassroom.future.model.StudyTask;
import com.virtualclassroom.future.repository.FocusSessionLogRepository;
import com.virtualclassroom.future.repository.StudyTaskRepository;
import com.virtualclassroom.model.Subject;
import com.virtualclassroom.model.User;
import com.virtualclassroom.service.ClassroomService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class StudyPlannerService {

    private final StudyTaskRepository taskRepo;
    private final FocusSessionLogRepository focusRepo;
    private final ClassroomService classroomService;

    public StudyPlannerService(StudyTaskRepository taskRepo,
                               FocusSessionLogRepository focusRepo,
                               ClassroomService classroomService) {
        this.taskRepo = taskRepo;
        this.focusRepo = focusRepo;
        this.classroomService = classroomService;
    }

    @Transactional
    public List<StudyTask> getOrSeedTasksForUser(User user) {
        if (taskRepo.countByUserId(user.getId()) == 0) {
            List<Subject> subjects = classroomService.getSubjectsForBranchAndYear(user.getBranch(), user.getAcademicYear());
            if (subjects.isEmpty()) {
                subjects = classroomService.getAllSubjects();
            }
            Subject first = subjects.isEmpty() ? null : subjects.get(0);
            Subject second = subjects.size() > 1 ? subjects.get(1) : first;

            createTask(user, first, "Review Unit 1 Core Concepts & Lecture Notes", LocalDate.now().plusDays(2));
            createTask(user, second, "Practice 5 Interview / Exam Problems in Code Lab", LocalDate.now().plusDays(5));
            createTask(user, first, "Complete Timed MCQ Quick Check", LocalDate.now().plusDays(7));
        }
        return taskRepo.findByUserIdOrderByCompletedAscCreatedAtDesc(user.getId());
    }

    @Transactional
    public StudyTask addTask(User user, Long subjectId, String title, LocalDate targetDate) {
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isEmpty()) {
            throw new IllegalArgumentException("Study task title cannot be empty.");
        }
        Subject subject = subjectId != null ? classroomService.getSubjectById(subjectId) : null;
        return createTask(user, subject, cleanTitle.length() > 180 ? cleanTitle.substring(0, 180) : cleanTitle, targetDate);
    }

    @Transactional
    public void toggleTask(User user, Long taskId) {
        StudyTask task = taskRepo.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Study task not found: " + taskId));
        if (!task.getUser().getId().equals(user.getId())) {
            throw new IllegalStateException("You can only modify your own study tasks.");
        }
        task.setCompleted(!task.isCompleted());
        taskRepo.save(task);
    }

    @Transactional
    public void deleteTask(User user, Long taskId) {
        StudyTask task = taskRepo.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Study task not found: " + taskId));
        if (!task.getUser().getId().equals(user.getId())) {
            throw new IllegalStateException("You can only delete your own study tasks.");
        }
        taskRepo.delete(task);
    }

    @Transactional
    public FocusSessionLog logFocusSession(User user, Long subjectId, int focusMinutes, String label) {
        int clampedMinutes = Math.max(1, Math.min(180, focusMinutes));
        Subject subject = subjectId != null ? classroomService.getSubjectById(subjectId) : null;

        FocusSessionLog log = new FocusSessionLog();
        log.setUser(user);
        log.setSubject(subject);
        log.setFocusMinutes(clampedMinutes);
        String cleanLabel = (label == null || label.isBlank()) ? "Pomodoro Focus Block" : label.trim();
        log.setLabel(cleanLabel.length() > 120 ? cleanLabel.substring(0, 120) : cleanLabel);
        return focusRepo.save(log);
    }

    public List<FocusSessionLog> getRecentFocusSessions(Long userId) {
        return focusRepo.findTop15ByUserIdOrderByCompletedAtDesc(userId);
    }

    public int getTotalFocusMinutes(Long userId) {
        return focusRepo.findByUserId(userId).stream()
                .mapToInt(FocusSessionLog::getFocusMinutes)
                .sum();
    }

    private StudyTask createTask(User user, Subject subject, String title, LocalDate targetDate) {
        StudyTask task = new StudyTask();
        task.setUser(user);
        task.setSubject(subject);
        task.setTitle(title);
        task.setTargetDate(targetDate);
        task.setCompleted(false);
        return taskRepo.save(task);
    }
}
