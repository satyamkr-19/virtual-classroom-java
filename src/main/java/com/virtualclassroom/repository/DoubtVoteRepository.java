package com.virtualclassroom.repository;

import com.virtualclassroom.model.DoubtVote;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DoubtVoteRepository extends JpaRepository<DoubtVote, Long> {
    boolean existsByUserIdAndTargetTypeAndTargetId(Long userId, String targetType, Long targetId);
}
