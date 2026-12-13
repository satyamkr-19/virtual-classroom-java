package com.virtualclassroom.future.controller;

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
import java.util.List;

@Controller
public class WhiteboardController {

    private final ClassroomService classroomService;
    private final UserService userService;

    public WhiteboardController(ClassroomService classroomService, UserService userService) {
        this.classroomService = classroomService;
        this.userService = userService;
    }

    @GetMapping("/future/whiteboard")
    public String whiteboardPage(@RequestParam(required = false) Long subjectId, Model model) {
        List<Subject> subjects = classroomService.getAllSubjects();
        Subject activeSubject = subjectId != null
                ? classroomService.getSubjectById(subjectId)
                : (!subjects.isEmpty() ? subjects.get(0) : null);
        model.addAttribute("subjects", subjects);
        model.addAttribute("activeSubject", activeSubject);
        return "future/whiteboard";
    }

    @MessageMapping("/whiteboard/{subjectId}")
    @SendTo("/topic/whiteboard/{subjectId}")
    public StrokeEvent broadcastStroke(@DestinationVariable Long subjectId,
                                       @Payload StrokeEvent event,
                                       Principal principal) {
        if (principal == null || event == null) return null;
        User user = userService.getByUsername(principal.getName());
        return new StrokeEvent(event.type(), event.x1(), event.y1(), event.x2(), event.y2(),
                event.color(), event.width(), user.getFullName());
    }

    public record StrokeEvent(String type, double x1, double y1, double x2, double y2,
                              String color, int width, String author) {}
}
