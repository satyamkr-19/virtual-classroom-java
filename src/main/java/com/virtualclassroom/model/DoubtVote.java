package com.virtualclassroom.model;

import jakarta.persistence.*;

@Entity
@Table(name = "doubt_votes",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "target_type", "target_id"}))
public class DoubtVote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "target_type", nullable = false, length = 20)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    public DoubtVote() {}

    public DoubtVote(Long userId, String targetType, Long targetId) {
        this.userId = userId;
        this.targetType = targetType;
        this.targetId = targetId;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
}
