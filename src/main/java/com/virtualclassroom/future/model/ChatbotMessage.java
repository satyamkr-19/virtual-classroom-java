package com.virtualclassroom.future.model;

import com.virtualclassroom.model.User;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "chatbot_messages")
public class ChatbotMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 10)
    private String senderType; // USER or BOT

    @Column(nullable = false, length = 3000)
    private String content;

    @Column(length = 20)
    private String mode = "LOCAL";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public ChatbotMessage() {}

    public ChatbotMessage(User user, String senderType, String content, String mode) {
        this.user = user;
        this.senderType = senderType;
        this.content = content;
        this.mode = mode;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getSenderType() { return senderType; }
    public String getContent() { return content; }
    public String getMode() { return mode; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
