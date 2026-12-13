package com.virtualclassroom.controller;

import com.virtualclassroom.model.User;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/doubts")
public class DoubtController {

    private final ClassroomService classroomService;
    private final UserService userService;

    public DoubtController(ClassroomService classroomService, UserService userService) {
        this.classroomService = classroomService;
        this.userService = userService;
    }

    @GetMapping
    public String listDoubts(@RequestParam(required = false) Long subjectId,
                             @RequestParam(required = false) Boolean resolved,
                             @RequestParam(required = false) String q,
                             Model model) {
        model.addAttribute("doubts", classroomService.searchDoubts(subjectId, resolved, q));
        model.addAttribute("subjects", classroomService.getAllSubjects());
        model.addAttribute("selectedSubjectId", subjectId);
        model.addAttribute("selectedResolved", resolved);
        model.addAttribute("searchQuery", q);
        return "doubts/list";
    }

    @PostMapping("/ask")
    public String askDoubt(@RequestParam String title,
                           @RequestParam String content,
                           @RequestParam Long subjectId,
                           Authentication authentication,
                           RedirectAttributes redirectAttributes) {
        User user = userService.getByUsername(authentication.getName());
        var created = classroomService.askDoubt(title, content, subjectId, user);
        redirectAttributes.addFlashAttribute("successMsg", "Your doubt has been posted.");
        return "redirect:/doubts/" + created.getId();
    }

    @GetMapping("/{id}")
    public String viewDoubt(@PathVariable Long id, Model model) {
        model.addAttribute("doubt", classroomService.getDoubtById(id));
        return "doubts/detail";
    }

    @PostMapping("/{id}/answer")
    public String postAnswer(@PathVariable Long id,
                             @RequestParam String content,
                             Authentication authentication,
                             RedirectAttributes redirectAttributes) {
        User author = userService.getByUsername(authentication.getName());
        classroomService.answerDoubt(id, content, author);
        redirectAttributes.addFlashAttribute("successMsg", "Answer posted.");
        return "redirect:/doubts/" + id;
    }

    @PostMapping("/{id}/upvote")
    public String upvoteQuestion(@PathVariable Long id, Authentication authentication) {
        User user = userService.getByUsername(authentication.getName());
        classroomService.upvoteQuestion(id, user);
        return "redirect:/doubts/" + id;
    }

    @PostMapping("/answers/{answerId}/upvote")
    public String upvoteAnswer(@PathVariable Long answerId,
                               @RequestParam Long questionId,
                               Authentication authentication) {
        User user = userService.getByUsername(authentication.getName());
        classroomService.upvoteAnswer(answerId, user);
        return "redirect:/doubts/" + questionId;
    }

    @PostMapping("/answers/{answerId}/accept")
    public String acceptAnswer(@PathVariable Long answerId,
                               @RequestParam Long questionId,
                               Authentication authentication,
                               RedirectAttributes redirectAttributes) {
        try {
            User actor = userService.getByUsername(authentication.getName());
            classroomService.markAnswerAccepted(answerId, actor);
            redirectAttributes.addFlashAttribute("successMsg", "Answer marked as accepted.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/doubts/" + questionId;
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String deleteQuestion(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        classroomService.deleteQuestion(id);
        redirectAttributes.addFlashAttribute("successMsg", "Question deleted.");
        return "redirect:/doubts";
    }

    @PostMapping("/answers/{answerId}/delete")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String deleteAnswer(@PathVariable Long answerId,
                               @RequestParam Long questionId,
                               RedirectAttributes redirectAttributes) {
        classroomService.deleteAnswer(answerId);
        redirectAttributes.addFlashAttribute("successMsg", "Answer deleted.");
        return "redirect:/doubts/" + questionId;
    }
}
