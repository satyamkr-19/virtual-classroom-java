package com.virtualclassroom.controller;

import com.virtualclassroom.model.ChatMessage;
import com.virtualclassroom.model.Subject;
import com.virtualclassroom.model.User;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.UserService;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.security.Principal;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
public class ChatController {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final ClassroomService classroomService;
    private final UserService userService;

    public ChatController(ClassroomService classroomService, UserService userService) {
        this.classroomService = classroomService;
        this.userService = userService;
    }

    @GetMapping("/chat")
    public String chatRoom(@RequestParam(required = false) Long subjectId, Model model) {
        List<Subject> subjects = classroomService.getAllSubjects();
        Subject activeSubject = null;
        if (subjectId != null) {
            activeSubject = classroomService.getSubjectById(subjectId);
        } else if (!subjects.isEmpty()) {
            activeSubject = subjects.get(0);
        }

        model.addAttribute("subjects", subjects);
        model.addAttribute("activeSubject", activeSubject);
        model.addAttribute("messages", activeSubject != null
                ? classroomService.getRecentChatMessages(activeSubject.getId())
                : List.of());
        return "chat/room";
    }

    @MessageMapping("/chat/{subjectId}")
    @SendTo("/topic/chat/{subjectId}")
    public ChatPayload sendMessage(@DestinationVariable Long subjectId,
                                   @Payload ChatInput input,
                                   Principal principal) {
        if (principal == null || input == null || input.content() == null || input.content().isBlank()) {
            return null;
        }
        User sender = userService.getByUsername(principal.getName());
        ChatMessage saved = classroomService.saveChatMessage(subjectId, sender, input.content());
        return new ChatPayload(
                saved.getId(),
                sender.getFullName(),
                sender.getUsername(),
                sender.getRole().name(),
                saved.getContent(),
                saved.getSentAt().format(TIME_FMT)
        );
    }

    public record ChatInput(String content) {}

    public record ChatPayload(Long id, String senderName, String senderUsername,
                              String senderRole, String content, String sentTime) {}
}
