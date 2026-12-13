package com.virtualclassroom.controller;

import com.virtualclassroom.model.Quiz;
import com.virtualclassroom.model.QuizAttempt;
import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.service.AssessmentService;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
@RequestMapping("/quizzes")
public class QuizController {

    private final AssessmentService assessmentService;
    private final ClassroomService classroomService;
    private final UserService userService;

    public QuizController(AssessmentService assessmentService,
                          ClassroomService classroomService,
                          UserService userService) {
        this.assessmentService = assessmentService;
        this.classroomService = classroomService;
        this.userService = userService;
    }

    @GetMapping
    public String listQuizzes(Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        model.addAttribute("quizzes", assessmentService.getQuizzesForUser(user));
        model.addAttribute("subjects", classroomService.getAllSubjects());
        if (user.getRole() == Role.STUDENT) {
            model.addAttribute("attempts", assessmentService.getStudentAttempts(user.getId()));
        }
        return "quizzes/list";
    }

    @PostMapping("/create")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String createQuiz(@RequestParam String title,
                             @RequestParam(required = false) String description,
                             @RequestParam Long subjectId,
                             @RequestParam(defaultValue = "15") int timeLimitMinutes,
                             Authentication authentication,
                             RedirectAttributes redirectAttributes) {
        User creator = userService.getByUsername(authentication.getName());
        Quiz quiz = assessmentService.createQuiz(title, description, subjectId, timeLimitMinutes, creator);
        redirectAttributes.addFlashAttribute("successMsg", "Quiz created! Add MCQ questions below.");
        return "redirect:/quizzes/" + quiz.getId();
    }

    @GetMapping("/{id}")
    public String viewQuiz(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        Quiz quiz = assessmentService.getQuizById(id);
        model.addAttribute("quiz", quiz);
        if (user.getRole() == Role.FACULTY || user.getRole() == Role.ADMIN) {
            model.addAttribute("attempts", assessmentService.getQuizAttempts(id));
        } else {
            model.addAttribute("myAttempts", assessmentService.getStudentAttempts(user.getId()).stream()
                    .filter(a -> a.getQuiz().getId().equals(id)).toList());
        }
        return "quizzes/detail";
    }

    @PostMapping("/{id}/questions")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String addQuestion(@PathVariable Long id,
                              @RequestParam String questionText,
                              @RequestParam String optionA,
                              @RequestParam String optionB,
                              @RequestParam String optionC,
                              @RequestParam String optionD,
                              @RequestParam String correctOption,
                              @RequestParam(defaultValue = "1") int marks,
                              RedirectAttributes redirectAttributes) {
        assessmentService.addQuizQuestion(id, questionText, optionA, optionB, optionC, optionD, correctOption, marks);
        redirectAttributes.addFlashAttribute("successMsg", "Question added to quiz.");
        return "redirect:/quizzes/" + id;
    }

    @PostMapping("/{id}/submit")
    public String submitQuiz(@PathVariable Long id,
                             @RequestParam Map<String, String> params,
                             Authentication authentication,
                             RedirectAttributes redirectAttributes) {
        User student = userService.getByUsername(authentication.getName());
        QuizAttempt attempt = assessmentService.submitQuiz(id, student, params);
        redirectAttributes.addFlashAttribute("successMsg",
                "Quiz submitted! Score: " + attempt.getScore() + " / " + attempt.getTotalMarks()
                        + " (" + attempt.getPercentage() + "%)");
        return "redirect:/quizzes/" + id;
    }

    @PostMapping("/{id}/questions/{questionId}/delete")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String deleteQuestion(@PathVariable Long id,
                                 @PathVariable Long questionId,
                                 RedirectAttributes redirectAttributes) {
        assessmentService.deleteQuizQuestion(id, questionId);
        redirectAttributes.addFlashAttribute("successMsg", "Question removed from quiz.");
        return "redirect:/quizzes/" + id;
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String deleteQuiz(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        assessmentService.deleteQuiz(id);
        redirectAttributes.addFlashAttribute("successMsg", "Quiz deleted.");
        return "redirect:/quizzes";
    }
}
