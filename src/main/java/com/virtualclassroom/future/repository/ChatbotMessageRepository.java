package com.virtualclassroom.future.repository;

import com.virtualclassroom.future.model.ChatbotMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatbotMessageRepository extends JpaRepository<ChatbotMessage, Long> {
    List<ChatbotMessage> findTop30ByUserIdOrderByCreatedAtAsc(Long userId);
    void deleteByUserId(Long userId);
}
