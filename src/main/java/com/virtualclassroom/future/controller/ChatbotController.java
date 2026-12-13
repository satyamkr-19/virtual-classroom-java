package com.virtualclassroom.future.controller;

import com.virtualclassroom.future.model.ChatbotMessage;
import com.virtualclassroom.future.service.ChatbotService;
import com.virtualclassroom.model.User;
import com.virtualclassroom.service.UserService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/v1/chatbot")
public class ChatbotController {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final ChatbotService chatbotService;
    private final UserService userService;

    public ChatbotController(ChatbotService chatbotService, UserService userService) {
        this.chatbotService = chatbotService;
        this.userService = userService;
    }

    @GetMapping("/history")
    public Map<String, Object> history(Authentication authentication) {
        User user = userService.getByUsername(authentication.getName());
        List<Map<String, Object>> messages = chatbotService.getHistory(user.getId()).stream()
                .map(m -> Map.<String, Object>of(
                        "senderType", m.getSenderType(),
                        "content", m.getContent(),
                        "mode", m.getMode() != null ? m.getMode() : "LOCAL",
                        "time", m.getCreatedAt().format(TIME_FMT)
                ))
                .toList();
        return Map.of("mode", chatbotService.getActiveMode(), "messages", messages);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> chat(@RequestBody ChatAskRequest request,
                                                    Authentication authentication) {
        if (request == null || request.message() == null || request.message().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Message cannot be empty."));
        }
        User user = userService.getByUsername(authentication.getName());
        ChatbotMessage botReply = chatbotService.reply(user, request.message(), request.subjectId());
        return ResponseEntity.ok(Map.of(
                "reply", botReply.getContent(),
                "mode", botReply.getMode(),
                "time", botReply.getCreatedAt().format(TIME_FMT)
        ));
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamChat(@RequestBody ChatAskRequest request, Authentication authentication) {
        SseEmitter emitter = new SseEmitter(30_000L);
        if (request == null || request.message() == null || request.message().isBlank()) {
            try {
                emitter.send(SseEmitter.event().data(Map.of("error", "Message cannot be empty.")));
                emitter.complete();
            } catch (Exception ex) {
                emitter.completeWithError(ex);
            }
            return emitter;
        }

        User user = userService.getByUsername(authentication.getName());
        String msg = request.message();
        Long subjectId = request.subjectId();

        CompletableFuture.runAsync(() -> {
            try {
                ChatbotMessage botReply = chatbotService.reply(user, msg, subjectId);
                String fullText = botReply.getContent() != null ? botReply.getContent() : "";
                String mode = botReply.getMode() != null ? botReply.getMode() : "LOCAL";
                String time = botReply.getCreatedAt().format(TIME_FMT);

                emitter.send(SseEmitter.event().data(Map.of("mode", mode, "start", true)));

                // Stream tokens progressively in real time
                String[] tokens = fullText.split("(?<=\\s)");
                StringBuilder batch = new StringBuilder();
                for (int i = 0; i < tokens.length; i++) {
                    batch.append(tokens[i]);
                    if ((i + 1) % 2 == 0 || i == tokens.length - 1 || batch.length() >= 18) {
                        emitter.send(SseEmitter.event().data(Map.of("chunk", batch.toString())));
                        batch.setLength(0);
                        Thread.sleep(16);
                    }
                }

                emitter.send(SseEmitter.event().data(Map.of(
                        "done", true,
                        "mode", mode,
                        "time", time
                )));
                emitter.complete();
            } catch (Exception ex) {
                try {
                    emitter.send(SseEmitter.event().data(Map.of("error", "Could not stream AI reply.")));
                } catch (Exception ignored) {
                }
                emitter.complete();
            }
        });
        return emitter;
    }

    @DeleteMapping("/history")
    public Map<String, Object> clearHistory(Authentication authentication) {
        User user = userService.getByUsername(authentication.getName());
        chatbotService.clearHistory(user.getId());
        return Map.of("cleared", true);
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return chatbotService.getStatus();
    }

    @PostMapping("/config")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> configure(@RequestBody ChatConfigRequest request) {
        try {
            String provider = request != null ? request.provider() : "AUTO";
            chatbotService.configureProvider(
                    provider,
                    request != null ? request.apiKey() : null,
                    request != null ? request.model() : null,
                    request != null ? request.ollamaUrl() : null
            );
            return ResponseEntity.ok(chatbotService.getStatus());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    public record ChatAskRequest(String message, Long subjectId) {}

    public record ChatConfigRequest(String provider, String apiKey, String model, String ollamaUrl) {}
}
