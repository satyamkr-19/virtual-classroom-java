package com.virtualclassroom.repository;

import com.virtualclassroom.model.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findTop100BySubjectIdOrderBySentAtAsc(Long subjectId);
}
